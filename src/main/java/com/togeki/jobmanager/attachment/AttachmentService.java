package com.togeki.jobmanager.attachment;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;

import java.time.LocalDateTime;

import java.util.List;
import java.util.NoSuchElementException;

import com.togeki.jobmanager.application.Application;
import com.togeki.jobmanager.application.ApplicationService;
import com.togeki.jobmanager.storage.StorageService;
import com.togeki.jobmanager.user.CurrentUserService;
import com.togeki.jobmanager.user.UserRepository;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
public class AttachmentService {

    private static final Logger log =
            LoggerFactory.getLogger(
                    AttachmentService.class);

    private final AttachmentRepository attachmentRepository;
    private final ApplicationService applicationService;
    private final CurrentUserService currentUserService;
    private final UserRepository userRepository;
    private final StorageService storageService;
    private final AttachmentUploadValidator uploadValidator;

    public AttachmentService(
            AttachmentRepository attachmentRepository,
            ApplicationService applicationService,
            CurrentUserService currentUserService,
            UserRepository userRepository,
            StorageService storageService,
            AttachmentUploadValidator uploadValidator) {

        this.attachmentRepository = attachmentRepository;
        this.applicationService = applicationService;
        this.currentUserService = currentUserService;
        this.userRepository = userRepository;
        this.storageService = storageService;
        this.uploadValidator = uploadValidator;
    }


    // Detached attachment metadata without storage keys
    public record AttachmentView(
            Long id,
            Long noteId,
            String originalFilename,
            String contentType,
            long sizeBytes,
            LocalDateTime uploadedAt) {
    }


    // Files for one application and account-wide storage usage
    public record AttachmentList(
            List<AttachmentView> attachments,
            long usedBytes,
            long maxBytes) {

        public AttachmentList {

            attachments = List.copyOf(attachments);
        }
    }


    // Validated download response data
    public record Download(
            String originalFilename,
            String contentType,
            byte[] content) {
    }


    // 1. Load private attachments and account storage usage
    @Transactional(readOnly = true)
    public AttachmentList findByApplicationId(
            Long applicationId) {

        Long userId =
                currentUserService.requireUserId();

        applicationService.findById(applicationId);

        List<AttachmentView> attachments =
                attachmentRepository
                    .findByApplication_UserIdAndApplication_IdOrderByUploadedAtDescIdDesc(
                        userId,
                        applicationId)
                    .stream()
                    .map(this::toView)
                    .toList();

        long usedBytes =
                attachmentRepository
                    .sumSizeBytesByUserId(userId);

        return new AttachmentList(
                attachments,
                usedBytes,
                AttachmentUploadValidator.MAX_USER_BYTES);
    }


    // 2. Upload a private attachment
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public AttachmentView upload(
            Long applicationId,
            String originalFilename,
            InputStream input) {

        Long userId =
                currentUserService.requireUserId();

        // Serialize uploads and deletions for this account
        lockAccount(userId);

        Application application =
                applicationService.findById(applicationId);

        // Validate the actual file data
        AttachmentUploadValidator.ValidatedUpload upload;

        try {

            upload = uploadValidator.validate(
                    originalFilename,
                    input);

        } catch (IOException ex) {

            throw new UncheckedIOException(
                    "ファイルを読み込めませんでした。",
                    ex);
        }

        // Recalculate quota after acquiring the account lock
        long usedBytes =
                attachmentRepository
                    .sumSizeBytesByUserId(userId);

        if (usedBytes < 0
                || usedBytes >
                    AttachmentUploadValidator.MAX_USER_BYTES
                    - upload.sizeBytes()) {

            throw new IllegalArgumentException(
                    "ファイルの保存容量が上限の500MBを超えています。");
        }

        // Never write an object without transaction synchronization
        requireTransactionSynchronization();

        String objectKey;

        try {

            objectKey =
                    storageService.store(
                        upload.content());

        } catch (IOException ex) {

            throw new UncheckedIOException(
                    "ファイルを保存できませんでした。",
                    ex);
        }

        // Remove the newly stored file if the transaction rolls back
        try {

            registerUploadCleanup(objectKey);

        } catch (RuntimeException ex) {

            deleteStoredObject(objectKey);

            throw ex;
        }

        Attachment attachment =
                new Attachment(
                    application,
                    upload.originalFilename(),
                    objectKey,
                    upload.contentType(),
                    upload.sizeBytes());

        return toView(
                attachmentRepository
                    .saveAndFlush(attachment));
    }


    // 3. Read an owned attachment for downloading
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Download download(
            Long applicationId,
            Long attachmentId) {

        Long userId =
                currentUserService.requireUserId();

        // Prevent concurrent deletion during file reading
        lockAccount(userId);

        applicationService.findById(applicationId);

        Attachment attachment =
                attachmentRepository
                    .findByIdAndApplication_UserIdAndApplication_Id(
                        attachmentId,
                        userId,
                        applicationId)
                    .orElseThrow(this::attachmentNotFound);

        long expectedSize =
                attachment.getSizeBytes();

        if (expectedSize <= 0
                || expectedSize >
                    AttachmentUploadValidator.MAX_FILE_BYTES) {

            throw new IllegalStateException(
                    "ファイルの保存情報が正しくありません。");
        }

        // Read a bounded amount while holding the account lock
        try (InputStream input =
                storageService.open(
                    attachment.getObjectKey())) {

            byte[] content =
                    input.readNBytes(
                        AttachmentUploadValidator.MAX_FILE_BYTES
                            + 1);

            if (content.length != expectedSize) {

                throw new IOException(
                        "Stored object size mismatch.");
            }

            return new Download(
                    attachment.getOriginalFilename(),
                    attachment.getContentType(),
                    content);

        } catch (IOException ex) {

            throw new UncheckedIOException(
                    "ファイルを読み込めませんでした。",
                    ex);
        }
    }


    // 4. Delete an owned attachment
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void delete(
            Long applicationId,
            Long attachmentId) {

        Long userId =
                currentUserService.requireUserId();

        lockAccount(userId);

        applicationService.findById(applicationId);

        Attachment attachment =
                attachmentRepository.findOwnedForUpdate(
                    attachmentId,
                    applicationId,
                    userId)
                    .orElseThrow(this::attachmentNotFound);

        requireTransactionSynchronization();

        String objectKey =
                attachment.getObjectKey();

        // Remove the physical object only after DB commit
        registerDeletionCleanup(objectKey);

        attachmentRepository.delete(attachment);

        attachmentRepository.flush();
    }


    // Acquire the database lock for the current account
    private void lockAccount(Long userId) {

        userRepository.findByIdForUpdate(userId)
                .orElseThrow(() ->
                    new NoSuchElementException(
                        "User account not found."));
    }


    // Ensure storage changes participate in a real transaction
    private void requireTransactionSynchronization() {

        if (!TransactionSynchronizationManager
                    .isActualTransactionActive()
                || !TransactionSynchronizationManager
                    .isSynchronizationActive()) {

            throw new IllegalStateException(
                    "An active transaction is required.");
        }
    }


    // Delete a new object when publication of metadata fails
    private void registerUploadCleanup(
            String objectKey) {

        TransactionSynchronizationManager
            .registerSynchronization(
                new TransactionSynchronization() {

                    @Override
                    public void afterCompletion(int status) {

                        if (status == STATUS_ROLLED_BACK) {

                            deleteStoredObject(objectKey);

                        } else if (status == STATUS_UNKNOWN) {

                            // Do not destroy a potentially committed object
                            log.warn(
                                "Unknown upload transaction status for object {}",
                                objectKey);
                        }
                    }
                });
    }


    // Delete an existing object only when its metadata is removed
    private void registerDeletionCleanup(
            String objectKey) {

        TransactionSynchronizationManager
            .registerSynchronization(
                new TransactionSynchronization() {

                    @Override
                    public void afterCompletion(int status) {

                        if (status == STATUS_COMMITTED) {

                            deleteStoredObject(objectKey);

                        } else if (status == STATUS_UNKNOWN) {

                            log.warn(
                                "Unknown deletion transaction status for object {}",
                                objectKey);
                        }
                    }
                });
    }


    // Cleanup failures are logged for later reconciliation
    private void deleteStoredObject(
            String objectKey) {

        try {

            storageService.delete(objectKey);

        } catch (IOException | RuntimeException ex) {

            log.error(
                    "Failed to clean up stored object {}",
                    objectKey,
                    ex);
        }
    }


    // Expose only the metadata required by the private UI
    private AttachmentView toView(
            Attachment attachment) {

        Long noteId =
                attachment.getNote() == null
                    ? null
                    : attachment.getNote().getId();

        return new AttachmentView(
                attachment.getId(),
                noteId,
                attachment.getOriginalFilename(),
                attachment.getContentType(),
                attachment.getSizeBytes(),
                attachment.getUploadedAt());
    }


    private NoSuchElementException attachmentNotFound() {

        return new NoSuchElementException(
                "Attachment not found.");
    }
}
