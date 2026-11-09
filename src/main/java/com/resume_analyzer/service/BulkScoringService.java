package com.resume_analyzer.service;

import com.resume_analyzer.dto.AiScoreResponse;
import com.resume_analyzer.dto.CandidateScore;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

@Slf4j
@Service
@RequiredArgsConstructor
public class BulkScoringService {

    private final AsyncAiScoringService asyncAiScoringService;

    public List<CandidateScore> scoreAllAsync(
            List<Map<String, Object>> resumes,
            String jdText,
            Double minConfidence) {

        double threshold = minConfidence != null ? minConfidence : 0.0;

        List<CompletableFuture<CandidateScore>> futures =
                resumes.stream()
                        .map(resume ->
                                asyncAiScoringService
                                        .scoreAsync(resume, jdText)
                                        .thenApply(ai ->
                                                mapToCandidate(resume, ai))
                                        .exceptionally(ex -> {
                                            // 🔥 Log but don't fail pipeline
                                            ex.printStackTrace();
                                            return fallbackCandidate(resume);
                                        })
                        )
                        .toList();

        return futures.stream()
                .map(CompletableFuture::join)
                .filter(cs ->
                        cs.getConfidence() != null &&
                                cs.getConfidence() >= threshold)
                .sorted((a, b) ->
                        Integer.compare(
                                safeScore(b.getOverallScore()),
                                safeScore(a.getOverallScore())
                        ))
                .toList();
    }

    // ================= MAPPERS =================

    private CandidateScore mapToCandidate(
            Map<String, Object> resume,
            AiScoreResponse ai) {

        CandidateScore cs = new CandidateScore();
        log.info("Mapped candidate: {}", cs);
        cs.setCandidateId((String) resume.get("candidateId"));
        cs.setName((String) resume.get("name"));
        cs.setEmail((String) resume.getOrDefault("email", ""));
        cs.setPhone((String) resume.getOrDefault("phone", ""));

        cs.setOverallScore(ai.getOverallScore());
        cs.setConfidence(ai.getConfidence());
        cs.setStrengths(ai.getStrengths());
        cs.setGaps(ai.getGaps());
        cs.setRecommendation(ai.getRecommendation());
        log.info("Mapped candidate: {}", cs);

        return cs;
    }

    private CandidateScore fallbackCandidate(
            Map<String, Object> resume) {

        CandidateScore cs = new CandidateScore();
        cs.setCandidateId((String) resume.get("candidateId"));
        cs.setName((String) resume.get("name"));
        cs.setEmail((String) resume.get("email"));
        cs.setPhone((String) resume.get("phone"));

        cs.setOverallScore(0);
        cs.setConfidence(0.0);
        cs.setStrengths(List.of("AI scoring failed"));
        cs.setGaps(List.of("Retry required"));
        cs.setRecommendation("Unable to evaluate");

        return cs;
    }

    private int safeScore(Integer score) {
        return score != null ? score : 0;
    }
}