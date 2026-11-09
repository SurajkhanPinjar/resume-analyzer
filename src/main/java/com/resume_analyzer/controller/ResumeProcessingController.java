package com.resume_analyzer.controller;

import com.resume_analyzer.dto.ProcessResultResponse;
import com.resume_analyzer.service.ResumeProcessingService;
import com.resume_analyzer.service.ResumeZipProcessingService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;

@RestController
@RequestMapping("/api/v1/process")
@RequiredArgsConstructor
public class ResumeProcessingController {

    private final ResumeProcessingService resumeProcessingService;
    private final ResumeZipProcessingService resumeZipProcessingService;

    /* ================= PDF PREVIEW ================= */

    @PostMapping(
            value = "/preview",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE
    )
    public ProcessResultResponse previewResults(

            @RequestPart("files") MultipartFile[] files,

            @RequestPart(value = "jd", required = false) String jdText,

            @RequestPart(value = "jdFile", required = false) MultipartFile jdFile,

            @RequestParam(value = "minConfidence", required = false)
            Double minConfidence
    ) {

        String finalJd = resolveJd(jdText, jdFile);

        return resumeProcessingService.preview(
                files,
                finalJd,
                minConfidence
        );
    }

    /* ================= ZIP PREVIEW ================= */

    @PostMapping(
            value = "/preview-zip",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE
    )
    public ProcessResultResponse previewZip(

            @RequestPart("file") MultipartFile zip,

            @RequestPart(value = "jd", required = false) String jdText,

            @RequestPart(value = "jdFile", required = false) MultipartFile jdFile,

            @RequestParam(value = "minConfidence", required = false)
            Double minConfidence
    ) {

        String finalJd = resolveJd(jdText, jdFile);

        return new ProcessResultResponse(
                resumeZipProcessingService.previewZip(
                        zip,
                        finalJd,
                        minConfidence
                )
        );
    }

    /* ================= JD RESOLUTION ================= */

    private String resolveJd(String jdText, MultipartFile jdFile) {

        if (jdText != null && !jdText.isBlank()) {
            return jdText;
        }

        if (jdFile != null && !jdFile.isEmpty()) {
            try {
                return new String(
                        jdFile.getBytes(),
                        StandardCharsets.UTF_8
                );
            } catch (Exception e) {
                throw new RuntimeException("Failed to read JD file", e);
            }
        }

        throw new IllegalArgumentException("Job Description is required");
    }

    /* ================= PDF EXCEL DOWNLOAD ================= */
    @PostMapping(
            value = "/download",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE,
            produces = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
    )
    public byte[] downloadExcel(

            @RequestPart("files") MultipartFile[] files,

            @RequestPart(value = "jd", required = false) String jdText,

            @RequestPart(value = "jdFile", required = false) MultipartFile jdFile,

            @RequestParam(value = "minConfidence", required = false)
            Double minConfidence
    ) {

        String finalJd = resolveJd(jdText, jdFile);

        return resumeProcessingService.process(
                files,
                finalJd,
                minConfidence
        );
    }


    /* ================= ZIP EXCEL DOWNLOAD ================= */
    @PostMapping(
            value = "/download-zip",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE,
            produces = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
    )
    public byte[] downloadZipExcel(

            @RequestPart("file") MultipartFile zip,

            @RequestPart(value = "jd", required = false) String jdText,

            @RequestPart(value = "jdFile", required = false) MultipartFile jdFile,

            @RequestParam(value = "minConfidence", required = false)
            Double minConfidence
    ) {

        String finalJd = resolveJd(jdText, jdFile);

        return resumeZipProcessingService.processZip(
                zip,
                finalJd,
                minConfidence
        );
    }
}