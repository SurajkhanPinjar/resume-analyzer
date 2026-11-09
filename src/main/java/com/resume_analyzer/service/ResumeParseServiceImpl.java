package com.resume_analyzer.service;

import com.resume_analyzer.parser.PdfTextExtractor;
import com.resume_analyzer.parser.ResumeSectionParser;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStream;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class ResumeParseServiceImpl implements ResumeParseService {

    private final PdfTextExtractor pdfTextExtractor;
    private final ResumeSectionParser resumeSectionParser;

    // ================= MULTI RESUME =================

    @Override
    public List<Map<String, Object>> parse(MultipartFile[] files) {

        List<Map<String, Object>> resumes = new ArrayList<>();
        int counter = 1;

        for (MultipartFile file : files) {
            Map<String, Object> resume = parseResume(file);

            resume.put(
                    "candidateId",
                    "CAND-" + String.format("%03d", counter++)
            );

            resumes.add(resume);
        }

        return resumes;
    }

    // ================= SINGLE RESUME =================

    @Override
    public Map<String, Object> parseResume(MultipartFile file) {

        Map<String, Object> resume = new HashMap<>();

        try (InputStream is = file.getInputStream()) {

            // 1️⃣ Extract raw text
            String rawText = pdfTextExtractor.extractText(is);
            resume.put("rawText", rawText);

            // 2️⃣ Structured parsing
            Map<String, Object> parsed =
                    resumeSectionParser.parse(rawText);

            // 3️⃣ Name
            resume.put(
                    "name",
                    safeString(
                            parsed.get("name"),
                            extractNameFromFile(file.getOriginalFilename())
                    )
            );

            // 4️⃣ Email (parser → regex fallback)
            resume.put(
                    "email",
                    safeString(
                            parsed.get("email"),
                            extractEmail(rawText)
                    )
            );

            // 5️⃣ Phone (parser → regex fallback)
            resume.put(
                    "phone",
                    safeString(
                            parsed.get("phone"),
                            extractPhone(rawText)
                    )
            );

            // 6️⃣ Other fields
            resume.put("skills", safeList(parsed.get("skills")));
            resume.put("experience", safeList(parsed.get("experience")));
            resume.put("education", safeList(parsed.get("education")));

            return resume;

        } catch (Exception e) {
            throw new RuntimeException(
                    "Failed to parse resume: " + file.getOriginalFilename(),
                    e
            );
        }
    }

    // ================= HELPERS =================

    private String extractNameFromFile(String fileName) {
        if (fileName == null) return "Unknown";

        return fileName
                .replace(".pdf", "")
                .replace("_", " ")
                .replace("-", " ")
                .trim();
    }

    private String safeString(Object value, String fallback) {
        if (value == null) return fallback;

        String s = value.toString().trim();
        return s.isEmpty() ? fallback : s;
    }

    @SuppressWarnings("unchecked")
    private List<String> safeList(Object value) {
        if (value instanceof List<?>) {
            return (List<String>) value;
        }
        return List.of();
    }

    // ================= REGEX FALLBACKS =================

    private static final Pattern EMAIL_PATTERN =
            Pattern.compile(
                    "[a-zA-Z0-9._%+-]+@[a-zA-Z0-9.-]+\\.[a-zA-Z]{2,}"
            );

    /**
     * Handles:
     * +91 9876543210
     * 9876543210
     * +919876543210
     */
    private static final Pattern PHONE_PATTERN =
            Pattern.compile(
                    "(\\+?\\d{1,3}[\\s-]?)?\\d{10}"
            );

    private String extractEmail(String text) {
        if (text == null) return "";
        Matcher m = EMAIL_PATTERN.matcher(text);
        return m.find() ? m.group() : "";
    }

    private String extractPhone(String text) {
        if (text == null) return "";
        Matcher m = PHONE_PATTERN.matcher(text);
        return m.find() ? m.group() : "";
    }
}