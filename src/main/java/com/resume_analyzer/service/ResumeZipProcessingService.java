package com.resume_analyzer.service;

import com.resume_analyzer.dto.CandidateScore;
import com.resume_analyzer.utils.InMemoryMultipartFile;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayOutputStream;
import java.nio.file.Paths;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

@Service
@RequiredArgsConstructor
public class ResumeZipProcessingService {

    private static final int MAX_PDF_SIZE_MB = 10;
    private static final int MAX_FILES_IN_ZIP = 100;

    private final ResumeParseService resumeParserService;
    private final BulkScoringService bulkScoringService;
    private final ExcelExportService excelExportService;

    /* ===================== ZIP → EXCEL ===================== */
    public byte[] processZip(
            MultipartFile zipFile,
            String jdText,
            Double minConfidence) {

        List<CandidateScore> ranked =
                processZipInternal(zipFile, jdText, minConfidence);

        return excelExportService.export(ranked);
    }

    /* ===================== ZIP → PREVIEW ===================== */
    public List<CandidateScore> previewZip(
            MultipartFile zipFile,
            String jdText,
            Double minConfidence) {

        return processZipInternal(zipFile, jdText, minConfidence);
    }

    /* ===================== CORE ZIP LOGIC ===================== */
    private List<CandidateScore> processZipInternal(
            MultipartFile zipFile,
            String jdText,
            Double minConfidence) {

        if (zipFile == null || zipFile.isEmpty()) {
            throw new IllegalArgumentException("ZIP file is required");
        }

        if (jdText == null || jdText.isBlank()) {
            throw new IllegalArgumentException("Job Description is required");
        }

        // 1️⃣ Extract PDFs
        List<MultipartFile> extractedPdfs = unzip(zipFile);

        if (extractedPdfs.isEmpty()) {
            throw new IllegalArgumentException(
                    "No valid PDF resumes found in ZIP");
        }

        // 2️⃣ Parse resumes
        List<Map<String, Object>> resumes =
                resumeParserService.parse(
                        extractedPdfs.toArray(new MultipartFile[0])
                );

        // 3️⃣ Score resumes
        double threshold = minConfidence != null ? minConfidence : 0.0;

        return bulkScoringService.scoreAllAsync(
                resumes,
                jdText,
                threshold
        );
    }

    /* ===================== ZIP UNZIP ===================== */
    private List<MultipartFile> unzip(MultipartFile zipFile) {

        List<MultipartFile> files = new ArrayList<>();
        Set<String> processedNames = new HashSet<>();

        try (ZipInputStream zis =
                     new ZipInputStream(zipFile.getInputStream())) {

            ZipEntry entry;
            int fileCount = 0;

            while ((entry = zis.getNextEntry()) != null) {

                if (++fileCount > MAX_FILES_IN_ZIP) {
                    throw new IllegalArgumentException(
                            "ZIP contains too many files (limit " +
                                    MAX_FILES_IN_ZIP + ")");
                }

                String entryName = entry.getName();

                // 🚫 FILTER JUNK
                if (entry.isDirectory()) continue;
                if (!entryName.toLowerCase().endsWith(".pdf")) continue;
                if (entryName.startsWith("__MACOSX")) continue;
                if (entryName.contains("/._")) continue;

                String fileName =
                        Paths.get(entryName)
                                .getFileName()
                                .toString();

                if (!processedNames.add(fileName)) {
                    continue; // skip duplicate names
                }

                byte[] content = readWithLimit(zis);

                MultipartFile pdf =
                        new InMemoryMultipartFile(
                                "files",
                                fileName,
                                "application/pdf",
                                content
                        );

                files.add(pdf);
            }

        } catch (Exception e) {
            throw new RuntimeException("ZIP processing failed", e);
        }

        return files;
    }

    /* ===================== SAFE READ ===================== */
    private byte[] readWithLimit(ZipInputStream zis) throws Exception {

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int totalRead = 0;
        int read;

        while ((read = zis.read(buffer)) != -1) {
            totalRead += read;

            if (totalRead > MAX_PDF_SIZE_MB * 1024 * 1024) {
                throw new IllegalArgumentException(
                        "PDF exceeds " + MAX_PDF_SIZE_MB + "MB limit");
            }

            out.write(buffer, 0, read);
        }

        return out.toByteArray();
    }
}