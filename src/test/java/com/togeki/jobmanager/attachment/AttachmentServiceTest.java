package com.togeki.jobmanager.attachment;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;

import java.nio.charset.StandardCharsets;

import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;

import com.togeki.jobmanager.application.Application;
import com.togeki.jobmanager.application.ApplicationService;
import com.togeki.jobmanager.storage.StorageService;
import com.togeki.jobmanager.user.AppUser;
import com.togeki.jobmanager.user.CurrentUserService;
import com.togeki.jobmanager.user.UserRepository;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

import com.togeki.jobmanager.note.NoteRepository;

@ExtendWith(MockitoExtension.class)
class AttachmentServiceTest {

    private static final Long USER_ID = 1L;
    private static final Long APPLICATION_ID = 10L;
    private static final Long ATTACHMENT_ID = 100L;

    private static final String OBJECT_KEY =
            "530fb397-80b0-47d0-991f-9b4831ea271a";

    private static final long MAX_USER_BYTES =
            AttachmentUploadValidator.MAX_USER_BYTES;

    @Mock
    private AttachmentRepository attachmentRepository;

    @Mock
    private ApplicationService applicationService;

    @Mock
    private CurrentUserService currentUserService;

    @Mock
    private UserRepository userRepository;

    @Mock
    private StorageService storageService;

    @Mock
    private Application application;

    @Mock
    private AppUser user;

    @Mock
    private NoteRepository noteRepository;

    private AttachmentService service;


    @BeforeEach
    void setUp() {

        service = new AttachmentService(
                attachmentRepository,
                applicationService,
                currentUserService,
                userRepository,
                storageService,
                new AttachmentUploadValidator(),
                noteRepository);

        // Simulate transaction synchronization for unit tests
        TransactionSynchronizationManager
                .setActualTransactionActive(true);

        TransactionSynchronizationManager
                .initSynchronization();
    }


    @AfterEach
    void tearDown() {

        TransactionSynchronizationManager
                .clearSynchronization();

        TransactionSynchronizationManager
                .setActualTransactionActive(false);
    }


    @Test
    void loadsOwnedAttachmentsAndAccountUsage() {

        when(currentUserService.requireUserId())
                .thenReturn(USER_ID);

        when(applicationService.findById(APPLICATION_ID))
                .thenReturn(application);

        Attachment attachment = existingAttachment();

        when(attachmentRepository
                .findByApplication_UserIdAndApplication_IdOrderByUploadedAtDescIdDesc(
                    USER_ID,
                    APPLICATION_ID))
                .thenReturn(List.of(attachment));

        when(attachmentRepository
                .sumSizeBytesByUserId(USER_ID))
                .thenReturn(1024L);

        var result =
                service.findByApplicationId(APPLICATION_ID);

        assertEquals(1, result.attachments().size());

        assertEquals(
                ATTACHMENT_ID,
                result.attachments().getFirst().id());

        assertEquals(
                "sample.txt",
                result.attachments()
                    .getFirst()
                    .originalFilename());

        assertEquals(1024L, result.usedBytes());

        assertEquals(MAX_USER_BYTES, result.maxBytes());

        verifyNoInteractions(storageService);
    }


    @Test
    void uploadsAtExactQuotaBoundary()
            throws IOException {

        allowOwnedOperation();

        // Three bytes of remaining storage
        when(attachmentRepository
                .sumSizeBytesByUserId(USER_ID))
                .thenReturn(MAX_USER_BYTES - 3);

        when(storageService.store(any(byte[].class)))
                .thenReturn(OBJECT_KEY);

        when(attachmentRepository
                .saveAndFlush(any(Attachment.class)))
                .thenAnswer(invocation -> {

                    Attachment attachment =
                            invocation.getArgument(0);

                    ReflectionTestUtils.setField(
                            attachment,
                            "id",
                            ATTACHMENT_ID);

                    return attachment;
                });

        var result = service.upload(
                APPLICATION_ID,
                "メモ.txt",
                input("abc"));

        assertEquals(ATTACHMENT_ID, result.id());
        assertEquals("メモ.txt", result.originalFilename());
        assertEquals("text/plain", result.contentType());
        assertEquals(3L, result.sizeBytes());
        assertNull(result.noteId());

        // Lock the user before checking the account quota
        var order = inOrder(
                userRepository,
                applicationService,
                attachmentRepository,
                storageService);

        order.verify(userRepository)
                .findByIdForUpdate(USER_ID);

        order.verify(applicationService)
                .findById(APPLICATION_ID);

        order.verify(attachmentRepository)
                .sumSizeBytesByUserId(USER_ID);

        order.verify(storageService)
                .store(any(byte[].class));

        order.verify(attachmentRepository)
                .saveAndFlush(any(Attachment.class));

        completeTransaction(
                TransactionSynchronization.STATUS_COMMITTED);

        verify(storageService, never())
                .delete(anyString());
    }


    @Test
    void rejectsUploadsExceedingAccountQuota() {

        allowOwnedOperation();

        when(attachmentRepository
                .sumSizeBytesByUserId(USER_ID))
                .thenReturn(MAX_USER_BYTES - 2);

        assertThrows(
                IllegalArgumentException.class,
                () -> service.upload(
                    APPLICATION_ID,
                    "sample.txt",
                    input("abc")));

        verifyNoInteractions(storageService);

        verify(attachmentRepository, never())
                .saveAndFlush(any(Attachment.class));
    }


    @Test
    void rejectsInvalidFilesBeforeWritingStorage() {

        allowOwnedOperation();

        assertThrows(
                IllegalArgumentException.class,
                () -> service.upload(
                    APPLICATION_ID,
                    "fake.pdf",
                    input("Not a PDF")));

        verifyNoInteractions(
                storageService,
                attachmentRepository);
    }


    @Test
    void rejectsForeignApplicationUploads() {

        when(currentUserService.requireUserId())
                .thenReturn(USER_ID);

        when(userRepository.findByIdForUpdate(USER_ID))
                .thenReturn(Optional.of(user));

        when(applicationService.findById(APPLICATION_ID))
                .thenThrow(new NoSuchElementException());

        assertThrows(
                NoSuchElementException.class,
                () -> service.upload(
                    APPLICATION_ID,
                    "sample.txt",
                    input("abc")));

        verifyNoInteractions(
                attachmentRepository,
                storageService);
    }


    @Test
    void removesStoredObjectAfterUploadRollback()
            throws IOException {

        allowOwnedOperation();

        when(attachmentRepository
                .sumSizeBytesByUserId(USER_ID))
                .thenReturn(0L);

        when(storageService.store(any(byte[].class)))
                .thenReturn(OBJECT_KEY);

        when(attachmentRepository
                .saveAndFlush(any(Attachment.class)))
                .thenThrow(
                    new DataIntegrityViolationException(
                        "Synthetic database failure"));

        assertThrows(
                DataIntegrityViolationException.class,
                () -> service.upload(
                    APPLICATION_ID,
                    "sample.txt",
                    input("abc")));

        // Cleanup must wait for the transaction outcome
        verify(storageService, never())
                .delete(anyString());

        completeTransaction(
                TransactionSynchronization.STATUS_ROLLED_BACK);

        verify(storageService)
                .delete(OBJECT_KEY);
    }


    @Test
    void deletesStoredObjectOnlyAfterDatabaseCommit()
            throws IOException {

        allowOwnedOperation();

        Attachment attachment =
                existingAttachment();

        when(attachmentRepository.findOwnedForUpdate(
                ATTACHMENT_ID,
                APPLICATION_ID,
                USER_ID))
                .thenReturn(Optional.of(attachment));

        service.delete(
                APPLICATION_ID,
                ATTACHMENT_ID);

        verify(attachmentRepository)
                .delete(attachment);

        verify(attachmentRepository).flush();

        verifyNoInteractions(storageService);

        completeTransaction(
                TransactionSynchronization.STATUS_COMMITTED);

        verify(storageService)
                .delete(OBJECT_KEY);
    }


    @Test
    void preservesStoredObjectAfterDeletionRollback() {

        allowOwnedOperation();

        Attachment attachment =
                existingAttachment();

        when(attachmentRepository.findOwnedForUpdate(
                ATTACHMENT_ID,
                APPLICATION_ID,
                USER_ID))
                .thenReturn(Optional.of(attachment));

        doThrow(
                new DataIntegrityViolationException(
                    "Synthetic deletion failure"))
                .when(attachmentRepository)
                .flush();

        assertThrows(
                DataIntegrityViolationException.class,
                () -> service.delete(
                    APPLICATION_ID,
                    ATTACHMENT_ID));

        completeTransaction(
                TransactionSynchronization.STATUS_ROLLED_BACK);

        verifyNoInteractions(storageService);
    }


    @Test
    void downloadsAnOwnedAttachment()
            throws IOException {

        allowOwnedOperation();

        allowOwnedAttachmentRead();

        when(storageService.open(OBJECT_KEY))
                .thenReturn(input("abc"));

        var result = service.download(
                APPLICATION_ID,
                ATTACHMENT_ID);

        assertEquals(
                "sample.txt",
                result.originalFilename());

        assertEquals(
                "text/plain",
                result.contentType());

        assertArrayEquals(
                "abc".getBytes(StandardCharsets.UTF_8),
                result.content());
    }


    @Test
    void rejectsDownloadsAndDeletesOfForeignAttachments() {

        allowOwnedOperation();

        when(attachmentRepository
                .findByIdAndApplication_UserIdAndApplication_Id(
                    ATTACHMENT_ID,
                    USER_ID,
                    APPLICATION_ID))
                .thenReturn(Optional.empty());

        when(attachmentRepository.findOwnedForUpdate(
                ATTACHMENT_ID,
                APPLICATION_ID,
                USER_ID))
                .thenReturn(Optional.empty());

        assertThrows(
                NoSuchElementException.class,
                () -> service.download(
                    APPLICATION_ID,
                    ATTACHMENT_ID));

        assertThrows(
                NoSuchElementException.class,
                () -> service.delete(
                    APPLICATION_ID,
                    ATTACHMENT_ID));

        verifyNoInteractions(storageService);

        verify(attachmentRepository, never())
                .delete(any(Attachment.class));
    }


    @Test
    void rejectsStoredObjectsWithIncorrectSize()
            throws IOException {

        allowOwnedOperation();

        allowOwnedAttachmentRead();

        // Metadata declares three bytes
        when(storageService.open(OBJECT_KEY))
                .thenReturn(input("abcdef"));

        assertThrows(
                UncheckedIOException.class,
                () -> service.download(
                    APPLICATION_ID,
                    ATTACHMENT_ID));
    }


    @Test
    void doesNotSaveMetadataWhenStorageFails()
            throws IOException {

        allowOwnedOperation();

        when(attachmentRepository
                .sumSizeBytesByUserId(USER_ID))
                .thenReturn(0L);

        when(storageService.store(any(byte[].class)))
                .thenThrow(
                    new IOException(
                        "Synthetic disk failure"));

        assertThrows(
                UncheckedIOException.class,
                () -> service.upload(
                    APPLICATION_ID,
                    "sample.txt",
                    input("abc")));

        verify(attachmentRepository, never())
                .saveAndFlush(any(Attachment.class));

        assertTrue(
                TransactionSynchronizationManager
                    .getSynchronizations()
                    .isEmpty());
    }


    // Prepare an authenticated account and owned application
    private void allowOwnedOperation() {

        when(currentUserService.requireUserId())
                .thenReturn(USER_ID);

        when(userRepository.findByIdForUpdate(USER_ID))
                .thenReturn(Optional.of(user));

        when(applicationService.findById(APPLICATION_ID))
                .thenReturn(application);
    }


    // Prepare a readable attachment
    private void allowOwnedAttachmentRead() {

        when(attachmentRepository
                .findByIdAndApplication_UserIdAndApplication_Id(
                    ATTACHMENT_ID,
                    USER_ID,
                    APPLICATION_ID))
                .thenReturn(
                    Optional.of(existingAttachment()));
    }


    private Attachment existingAttachment() {

        Attachment attachment =
                new Attachment(
                    application,
                    "sample.txt",
                    OBJECT_KEY,
                    "text/plain",
                    3L);

        ReflectionTestUtils.setField(
                attachment,
                "id",
                ATTACHMENT_ID);

        return attachment;
    }


    private ByteArrayInputStream input(String value) {

        return new ByteArrayInputStream(
                value.getBytes(StandardCharsets.UTF_8));
    }


    // Simulate the transaction manager's completion callback
    private void completeTransaction(int status) {

        for (TransactionSynchronization synchronization :
                TransactionSynchronizationManager
                    .getSynchronizations()) {

            synchronization.afterCompletion(status);
        }
    }
}
