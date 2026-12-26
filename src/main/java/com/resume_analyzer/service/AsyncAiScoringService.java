package com.resume_analyzer.service;

import com.resume_analyzer.dto.AiScoreResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.concurrent.CompletableFuture;

@Service
@RequiredArgsConstructor
public class AsyncAiScoringService {

    private final AiScoringService aiScoringService;

    /**
     * Truly async AI scoring
     */
    @Async("aiExecutor")
    public CompletableFuture<AiScoreResponse> scoreAsync(
            Map<String, Object> resume,
            String jdText) {

        return CompletableFuture.completedFuture(aiScoringService.score(resume, jdText));
    }
}
