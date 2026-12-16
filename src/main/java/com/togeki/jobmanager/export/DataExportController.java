package com.togeki.jobmanager.export;

import java.nio.charset.StandardCharsets;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import org.springframework.stereotype.Controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
public class DataExportController {

    private static final ZoneId JAPAN_ZONE =
            ZoneId.of("Asia/Tokyo");

    private static final MediaType CSV_TYPE =
            new MediaType(
                "text",
                "csv",
                StandardCharsets.UTF_8);

    private static final MediaType ZIP_TYPE =
            MediaType.parseMediaType("application/zip");

    private final DataExportService exportService;

    public DataExportController(
            DataExportService exportService) {

        this.exportService = exportService;
    }


    // Download the current application search results
    @GetMapping("/applications/export.csv")
    public ResponseEntity<byte[]> exportApplications(

            @RequestParam(defaultValue = "")
            String keyword,

            @RequestParam(defaultValue = "all")
            String status) {

        try {

            byte[] content =
                    exportService.exportApplications(
                        keyword,
                        status);

            return download(
                    "applications_" + dateSuffix() + ".csv",
                    CSV_TYPE,
                    content);

        } catch (CsvWriter.LimitExceededException ex) {

            return exportLimitResponse();
        }
    }


    // Download all private business records
    @GetMapping("/settings/export.zip")
    public ResponseEntity<byte[]> exportAccount() {

        try {

            byte[] content =
                    exportService.exportAccount();

            return download(
                    "jobmanager_export_"
                        + dateSuffix()
                        + ".zip",
                    ZIP_TYPE,
                    content);

        } catch (CsvWriter.LimitExceededException ex) {

            return exportLimitResponse();
        }
    }


    private ResponseEntity<byte[]> download(
            String filename,
            MediaType contentType,
            byte[] content) {

        String disposition =
                ContentDisposition.attachment()
                    .filename(filename)
                    .build()
                    .toString();

        return ResponseEntity.ok()
                .contentType(contentType)
                .contentLength(content.length)
                .header(
                    HttpHeaders.CONTENT_DISPOSITION,
                    disposition)
                .header(
                    "X-Content-Type-Options",
                    "nosniff")
                .cacheControl(CacheControl.noStore())
                .body(content);
    }


    private ResponseEntity<byte[]> exportLimitResponse() {

        String message =
                "エクスポートできるデータ容量を超えています。"
                + "応募一覧の場合は検索条件を絞り込んでください。";

        return ResponseEntity.status(413)
                .contentType(
                    new MediaType(
                        "text",
                        "plain",
                        StandardCharsets.UTF_8))
                .cacheControl(CacheControl.noStore())
                .body(message.getBytes(
                    StandardCharsets.UTF_8));
    }


    private String dateSuffix() {

        return LocalDate.now(JAPAN_ZONE)
                .format(DateTimeFormatter.BASIC_ISO_DATE);
    }
}
