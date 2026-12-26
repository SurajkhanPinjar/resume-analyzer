package com.resume_analyzer.controller;

import com.resume_analyzer.dto.ProcessResultResponse;
import com.resume_analyzer.service.ExcelExportService;
import com.resume_analyzer.service.ResumeProcessingService;
import com.resume_analyzer.service.ResumeZipProcessingService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

// /upload is protected by the existing session interceptor.
// The custom header prevents plain cross-origin form submissions.
@RestController
@RequiredArgsConstructor
@RequestMapping(value="/upload", headers="X-Resume-Review=1")
public class ReviewController {
    private final ResumeProcessingService resumes;
    private final ResumeZipProcessingService archives;
    private final ExcelExportService excel;

    @PostMapping(consumes="multipart/form-data")
    public ProcessResultResponse review(@RequestParam("files") MultipartFile[] files,
                                        @RequestParam("jd") String jd,
                                        @RequestParam("confidence") double confidence) {
        if (files.length == 0 || jd.isBlank() || !(confidence >= 0 && confidence <= 1))
            throw new IllegalArgumentException("Invalid review inputs");
        if (files.length == 1 && String.valueOf(files[0].getOriginalFilename())
                .toLowerCase(java.util.Locale.ROOT).endsWith(".zip"))
            return new ProcessResultResponse(archives.previewZip(files[0], jd, confidence));
        return resumes.preview(files, jd, confidence);
    }

    @PostMapping(consumes="application/json",
            produces="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    public byte[] export(@RequestBody ProcessResultResponse preview) {
        if (preview.getResults() == null || preview.getResults().isEmpty())
            throw new IllegalArgumentException("No review to export");
        return excel.export(preview.getResults());
    }
}
