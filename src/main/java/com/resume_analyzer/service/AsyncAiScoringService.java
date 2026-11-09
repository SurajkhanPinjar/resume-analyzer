package com.resume_analyzer.service;

import com.resume_analyzer.dto.AiScoreResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.concurrent.CompletableFuture;

@Service
@RequiredArgsConstructor
@Slf4j
public class AsyncAiScoringService {

    private final AiScoringService aiScoringService;

    /**
     * Truly async AI scoring
     */
    @Async("aiExecutor")
    public CompletableFuture<AiScoreResponse> scoreAsync(
            Map<String, Object> resume,
            String jdText) {

        return CompletableFuture.supplyAsync(() -> {
            try {
                return aiScoringService.score(resume, jdText);
            } catch (Exception e) {
                log.error("AI scoring failed for resume: {}",
                        resume.get("candidateId"), e);
                throw new RuntimeException(e);
            }
        });
    }
}