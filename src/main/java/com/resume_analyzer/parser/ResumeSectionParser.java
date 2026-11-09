package com.resume_analyzer.parser;

import org.springframework.stereotype.Component;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class ResumeSectionParser {

    // ================= REGEX =================

    private static final Pattern EMAIL_PATTERN =
            Pattern.compile(
                    "[a-zA-Z0-9._%+-]+@[a-zA-Z0-9.-]+\\.[a-zA-Z]{2,}");

    // Handles:
    // +91 9876543210
    // +91-9876543210
    // 9876543210
    // 98765 43210
    private static final Pattern PHONE_PATTERN =
            Pattern.compile(
                    "(\\+91[\\s-]?)?[6-9]\\d{4}[\\s-]?\\d{5}");

    // Name line heuristic (letters + spaces only)
    private static final Pattern NAME_PATTERN =
            Pattern.compile("^[A-Za-z][A-Za-z .]{3,50}$");

    // ================= MAIN =================

    public Map<String, Object> parse(String text) {

        Map<String, Object> result = new HashMap<>();

        String cleanText = normalize(text);

        result.put("email", extractEmail(cleanText));
        result.put("phone", extractPhone(cleanText));
        result.put("name", extractName(cleanText));
        result.put("skills", extractSkills(cleanText));
        result.put("experience", extractExperience(cleanText));
        result.put("education", extractEducation(cleanText));

        return result;
    }

    // ================= EXTRACTORS =================

    private String extractEmail(String text) {
        Matcher matcher = EMAIL_PATTERN.matcher(text);
        return matcher.find() ? matcher.group().trim() : "";
    }

    private String extractPhone(String text) {
        Matcher matcher = PHONE_PATTERN.matcher(text);
        return matcher.find()
                ? matcher.group().replaceAll("[^0-9+]", "")
                : "";
    }

    private String extractName(String text) {

        String[] lines = text.split("\\n");

        for (String line : lines) {
            String cleaned = line.trim();

            // Ignore obvious non-names
            if (cleaned.length() < 4) continue;
            if (cleaned.toLowerCase().contains("developer")) continue;
            if (cleaned.toLowerCase().contains("engineer")) continue;
            if (cleaned.contains("@")) continue;
            if (cleaned.matches(".*\\d.*")) continue;

            if (NAME_PATTERN.matcher(cleaned).matches()) {
                return cleaned;
            }
        }

        return "Unknown";
    }

    // ================= PLACEHOLDERS (OK FOR MVP) =================

    private List<String> extractSkills(String text) {
        List<String> skills = new ArrayList<>();

        if (text.toLowerCase().contains("java")) skills.add("Java");
        if (text.toLowerCase().contains("spring")) skills.add("Spring Boot");
        if (text.toLowerCase().contains("kafka")) skills.add("Kafka");
        if (text.toLowerCase().contains("mysql")) skills.add("MySQL");

        return skills;
    }

    private List<String> extractExperience(String text) {
        return List.of("Experience extracted from resume");
    }

    private List<String> extractEducation(String text) {
        return List.of("Education extracted from resume");
    }

    // ================= UTIL =================

    private String normalize(String text) {
        return text
                .replace("|", " ")
                .replace("\r", "")
                .replaceAll("[ ]{2,}", " ")
                .trim();
    }
}