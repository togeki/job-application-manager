package com.togeki.jobmanager.attachment;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.NoSuchElementException;

import com.togeki.jobmanager.application.ApplicationService;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/applications/{applicationId}/attachments")
public class AttachmentController {

    private static final Logger log =
            LoggerFactory.getLogger(
                    AttachmentController.class);

    private final AttachmentService attachmentService;
    private final ApplicationService applicationService;

    public AttachmentController(
            AttachmentService attachmentService,
            ApplicationService applicationService) {

        this.attachmentService = attachmentService;
        this.applicationService = applicationService;
    }

    // Upload a private attachment
    @PostMapping(
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseBody
    public ResponseEntity<String> upload(
            @PathVariable Long applicationId,
            @RequestParam(required = false) Long noteId,
            @RequestParam("file") MultipartFile file) {

        try {

            // Check ownership even for invalid uploads
            applicationService.findById(applicationId);

            if (file.isEmpty()) {

                throw new IllegalArgumentException(
                        "ファイルを選択してください。");
            }

            if (file.getSize() >
                    AttachmentUploadValidator.MAX_FILE_BYTES) {

                throw new IllegalArgumentException(
                        "ファイルサイズは10MB以内にしてください。");
            }

            try (var input = file.getInputStream()) {

                attachmentService.upload(
                        applicationId,
                        noteId,
                        file.getOriginalFilename(),
                        input);
            }

            return uploadResponse(
                    HttpStatus.CREATED,
                    "ファイルをアップロードしました。");

        } catch (NoSuchElementException ex) {

            return uploadResponse(
                    HttpStatus.NOT_FOUND,
                    "応募情報またはノートが見つかりません。");

        } catch (IllegalArgumentException ex) {

            return uploadResponse(
                    HttpStatus.BAD_REQUEST,
                    ex.getMessage());

        } catch (IOException | UncheckedIOException ex) {

            log.error("Attachment upload failed.", ex);

            return uploadResponse(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "ファイルを保存できませんでした。");
        }
    }

    // Download an owned attachment
    @GetMapping("/{attachmentId}/download")
    public ResponseEntity<byte[]> download(
            @PathVariable Long applicationId,
            @PathVariable Long attachmentId) {

        try {

            var download = attachmentService.download(
                    applicationId,
                    attachmentId);

            String disposition =
                    ContentDisposition.attachment()
                        .filename(
                            download.originalFilename(),
                            StandardCharsets.UTF_8)
                        .build()
                        .toString();

            return ResponseEntity.ok()
                    .contentType(
                        MediaType.APPLICATION_OCTET_STREAM)
                    .contentLength(download.content().length)
                    .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        disposition)
                    .header(
                        "X-Content-Type-Options",
                        "nosniff")
                    .cacheControl(CacheControl.noStore())
                    .body(download.content());

        } catch (NoSuchElementException ex) {

            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Attachment not found.");

        } catch (UncheckedIOException
                | IllegalStateException ex) {

            log.error("Attachment download failed.", ex);

            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "File is unavailable.");
        }
    }

    // Return a re-encoded preview of an owned image
    @GetMapping("/{attachmentId}/preview")
    public ResponseEntity<byte[]> preview(
            @PathVariable Long applicationId,
            @PathVariable Long attachmentId) {

        try {

            // Reuse the existing ownership and storage checks
            var download = attachmentService.download(
                    applicationId,
                    attachmentId);

            byte[] preview =
                    AttachmentImagePreview.render(download);

            return ResponseEntity.ok()
                    .contentType(MediaType.IMAGE_PNG)
                    .contentLength(preview.length)
                    .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        "inline; filename=\"preview.png\"")
                    .header(
                        "X-Content-Type-Options",
                        "nosniff")
                    .header(
                        "Content-Security-Policy",
                        "default-src 'none'; sandbox")
                    .cacheControl(CacheControl.noStore())
                    .body(preview);

        } catch (NoSuchElementException ex) {

            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Attachment not found.");

        } catch (IllegalArgumentException ex) {

            throw new ResponseStatusException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    "Image preview is unavailable.");

        } catch (UncheckedIOException
                | IllegalStateException ex) {

            log.error("Image preview failed.", ex);

            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "File is unavailable.");
        }
    }

    // Delete an owned attachment
    @PostMapping("/{attachmentId}/delete")
    public String delete(
            @PathVariable Long applicationId,
            @PathVariable Long attachmentId,
            RedirectAttributes redirectAttributes) {

        try {

            attachmentService.delete(
                    applicationId,
                    attachmentId);

        } catch (NoSuchElementException ex) {

            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Attachment not found.");
        }

        redirectAttributes.addFlashAttribute(
                "successMessage",
                "ファイルを削除しました。");

        return "redirect:/applications/"
                + applicationId
                + "#files";
    }

    // Link an existing file to an owned note
    @PostMapping("/{attachmentId}/link")
    public String linkToNote(
            @PathVariable Long applicationId,
            @PathVariable Long attachmentId,
            @RequestParam Long noteId,
            RedirectAttributes redirectAttributes) {

        try {

            attachmentService.linkToNote(
                    applicationId,
                    attachmentId,
                    noteId);

            redirectAttributes.addFlashAttribute(
                    "successMessage",
                    "ファイルをノートに関連付けました。");

        } catch (NoSuchElementException ex) {

            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Attachment or note not found.");

        } catch (IllegalStateException ex) {

            redirectAttributes.addFlashAttribute(
                    "errorMessage",
                    ex.getMessage());
        }

        return "redirect:/applications/"
                + applicationId
                + "#notes";
    }


    // Unlink a file while preserving the stored object
    @PostMapping("/{attachmentId}/unlink")
    public String unlinkFromNote(
            @PathVariable Long applicationId,
            @PathVariable Long attachmentId,
            @RequestParam Long noteId,
            RedirectAttributes redirectAttributes) {

        try {

            attachmentService.unlinkFromNote(
                    applicationId,
                    attachmentId,
                    noteId);

            redirectAttributes.addFlashAttribute(
                    "successMessage",
                    "ファイルの関連付けを解除しました。");

        } catch (NoSuchElementException ex) {

            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Attachment or note not found.");

        } catch (IllegalStateException ex) {

            redirectAttributes.addFlashAttribute(
                    "errorMessage",
                    ex.getMessage());
        }

        return "redirect:/applications/"
                + applicationId
                + "#notes";
    }

    // Return plain text for the upload UI
    private ResponseEntity<String> uploadResponse(
            HttpStatus status,
            String message) {

        return ResponseEntity.status(status)
                .contentType(
                    new MediaType(
                        "text",
                        "plain",
                        StandardCharsets.UTF_8))
                .cacheControl(CacheControl.noStore())
                .body(message);
    }
}
