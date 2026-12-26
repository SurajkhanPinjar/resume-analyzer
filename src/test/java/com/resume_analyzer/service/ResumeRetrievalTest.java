package com.resume_analyzer.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.resume_analyzer.ai.OllamaClient;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;


class ResumeRetrievalTest {
    private final Map<String,Object> resume = Map.of("rawText",
            "Skills: Java\nProjects\nEvent streaming\nExperience\nKafka consumers");

    private ResumeRetrieval engine(boolean offline) {
        return new ResumeRetrieval("test",1,true) {
            @Override double[] similarities(List<Passage> docs, String jd) {
                if (offline) throw new IllegalStateException();
                return new double[]{0,1,0};
            }
        };
    }

    @Test void semanticRetrieval() {
        var result = engine(false).retrieve(resume,"messaging");
        assertEquals("hybrid",result.mode());
        assertEquals("Projects",result.evidence().get(0).section());
    }

    @Test void fallbackAndIsolation() {
        var service = engine(true);
        var result = service.retrieve(resume,"Kafka");
        assertEquals("bm25",result.mode());
        assertEquals("Kafka consumers", result.evidence().get(0).text());
        assertEquals("Python",service.retrieve(Map.of("rawText","Python"),"Kafka").evidence().get(0).text());
    }

    @Test void directMode() {
        assertEquals("direct",engine(false).retrieve(Map.of(),"test").mode());
        assertEquals("direct",new ResumeRetrieval("test",1,false).retrieve(resume,"test").mode());
    }

    @Test void vectors() {
        assertEquals(1,ResumeRetrieval.cosine(new double[]{2}, new double[]{3}));
        assertThrows(IllegalStateException.class,()->ResumeRetrieval.cosine(new double[]{0},new double[]{1}));
    }

    @Test void scoringUsesOnlySelectedEvidence() {
        var client = new OllamaClient(null,null) {
            @Override public String callModel(String prompt) {
                assertTrue(prompt.contains("Kafka consumers"));
                assertFalse(prompt.contains("Event streaming"));
                return "{\"overallScore\":80,\"confidence\":0.8}";
            }
        };
        var score = new AiScoringServiceImpl(client,new ObjectMapper(),engine(true)).score(resume,"Kafka");
        assertEquals("E3",score.getEvidence().get(0).id());
        assertEquals(80,score.getOverallScore());
    }
}
