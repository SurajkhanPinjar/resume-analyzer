package com.resume_analyzer.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.resume_analyzer.ai.OllamaClient;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import static org.junit.jupiter.api.Assertions.*;

@ExtendWith(OutputCaptureExtension.class)
class RagTraceTest {
    private AiScoringServiceImpl scorer(boolean fail) {
        var model = new OllamaClient(null,null) {
            @Override public String callModel(String prompt) {
                if (fail) throw new IllegalStateException("PRIVATE_MODEL_MESSAGE");
                return "{\"overallScore\":80}";
            }
        };
        var retrieval = new ResumeRetrieval("test",1,true) {
            @Override double[] similarities(List<Passage> docs, String jd) {
                throw new IllegalStateException("PRIVATE_ERROR");
            }
        };
        return new AiScoringServiceImpl(model,new ObjectMapper(),retrieval);
    }

    @Test void safeSummary(CapturedOutput output) {
        scorer(false).score(Map.of("candidateId","CAND-001","rawText","Skills: PRIVATE_RESUME"),"PRIVATE_JOB");
        String logs=output.getAll();
        assertTrue(logs.contains("candidate=CAND-001 status=ok mode=bm25"));
        assertTrue(logs.contains("fallback=embedding_to_bm25"));
        assertTrue(logs.contains("contextReduction=") && logs.contains("llmMs="));
        assertFalse(logs.contains("PRIVATE_"));
        assertEquals(1,logs.lines().filter(l->l.contains("totalMs=")).count());
    }

    @Test void safeFailureAndCleanup(CapturedOutput output) {
        assertThrows(IllegalStateException.class, () -> scorer(true).score(
                Map.of("candidateId","PRIVATE_USER@example.org","rawText","PRIVATE_RESUME"),"PRIVATE_JOB"));
        assertTrue(output.getAll().contains("candidate=anonymous status=failed_generation"));
        assertFalse(output.getAll().contains("PRIVATE_"));
        assertEquals(0,RagTrace.current().chunks);
    }
}
