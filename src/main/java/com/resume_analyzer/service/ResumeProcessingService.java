package com.resume_analyzer.service;

import com.resume_analyzer.dto.CandidateScore;
import com.resume_analyzer.dto.ProcessResultResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class ResumeProcessingService {

    private final ResumeParseService resumeParserService;
    private final BulkScoringService bulkScoringService;
    private final ExcelExportService excelExportService;
    private final ObjectMapper objectMapper;

    /* ================= EXCEL DOWNLOAD ================= */

    public byte[] process(
            MultipartFile[] files,
            String jdRaw,
            Double minConfidence) {

        List<CandidateScore> ranked =
                processInternal(files, jdRaw, minConfidence);

        if (ranked.isEmpty()) {
            throw new IllegalStateException(
                    "No candidates matched the given Job Description");
        }

        return excelExportService.export(ranked);
    }

    /* ================= PREVIEW ================= */

    public ProcessResultResponse preview(
            MultipartFile[] files,
            String jdRaw,
            Double minConfidence) {

        List<CandidateScore> ranked =
                processInternal(files, jdRaw, minConfidence);

        return new ProcessResultResponse(ranked);
    }

    /* ================= CORE PIPELINE ================= */

    private List<CandidateScore> processInternal(
            MultipartFile[] files,
            String jdRaw,
            Double minConfidence) {

        if (files == null || files.length == 0) {
            throw new IllegalArgumentException("No resume files uploaded");
        }

        String jdText = normalizeJd(jdRaw);

        // 1️⃣ Parse resumes
        List<Map<String, Object>> resumes =
                resumeParserService.parse(files);

        if (resumes.isEmpty()) {
            throw new IllegalStateException("Failed to parse resumes");
        }

        // 2️⃣ Confidence threshold
        double threshold =
                minConfidence != null ? minConfidence : 0.0;

        // 3️⃣ Score
        return bulkScoringService.scoreAllAsync(
                resumes,
                jdText,
                threshold
        );
    }

    /* ================= JD NORMALIZATION ================= */

    private String normalizeJd(String jdRaw) {

        if (jdRaw == null || jdRaw.isBlank()) {
            throw new IllegalArgumentException("Job Description is required");
        }

        String trimmed = jdRaw.trim();

        // JSON → normalize to string
        if (isJson(trimmed)) {
            try {
                Map<String, Object> jdMap =
                        objectMapper.readValue(trimmed, Map.class);

                return objectMapper.writeValueAsString(jdMap);

            } catch (Exception e) {
                throw new IllegalArgumentException(
                        "Invalid JD JSON format", e);
            }
        }

        // Plain text
        return trimmed;
    }

    private boolean isJson(String input) {
        return input.startsWith("{") && input.endsWith("}");
    }
}