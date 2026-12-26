package com.resume_analyzer.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;
import org.springframework.http.MediaType;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class AdvancedRagTest {
    @Test void overlappingSentencesAndParentWindow() {
        String first="Built "+"a".repeat(400)+".";
        String overlap="Developed and exposed RESTful web services.";
        String last="Employed caching and performance optimization strategies. "+"b".repeat(399);
        var docs=ResumeRetrieval.children("Work Experience\n"+first+" "+overlap+" "+last);
        assertEquals(2,docs.size());
        for (var child:docs) assertTrue(child.passage().text().contains(overlap));
        assertTrue(ResumeRetrieval.compress(docs.get(0),Set.of("restful"),new HashSet<>())
                .contains("optimization strategies"));
    }

    @Test void compressionPreservesSourceAndDeduplicates() {
        var child=ResumeRetrieval.children("Skills: Java. Spring. Kafka. Redis. Python.").get(0);
        var seen=new HashSet<String>();
        assertEquals("Spring. Kafka. Redis.",ResumeRetrieval.compress(child,Set.of("kafka"),seen));
        assertEquals("",ResumeRetrieval.compress(child,Set.of("kafka"),seen));
    }

    @Test void expansionBounded() {
        assertEquals(4,ResumeRetrieval.queries("Role\n- Java\n- Kafka\n- Redis").size());
        assertEquals(1,ResumeRetrieval.queries("Java").size());
    }

    @Test void modelNamespaces() {
        assertNotEquals(PassageIndex.key("one","Java"),PassageIndex.key("two","Java"));
    }

    private static MockRestServiceServer bind(ResumeRetrieval service) {
        ReflectionTestUtils.setField(service,"rerank",true);
        return MockRestServiceServer.bindTo((RestTemplate)ReflectionTestUtils.getField(service,"client")).build();
    }

    @Test void multiQueryReusesVectorsAndReranks() {
        var service=new ResumeRetrieval("fake",1,true);
        var server=bind(service);
        for (String vectors:List.of("[[1,0]]","[[1,0],[0,1]]","[[0,1]]"))
            server.expect(requestTo("http://localhost:11434/api/embed"))
                .andRespond(withSuccess("{\"embeddings\":"+vectors+"}",MediaType.APPLICATION_JSON));
        server.expect(requestTo("http://127.0.0.1:8091/rerank"))
            .andRespond(withSuccess("{\"scores\":[0.01,0.99]}",MediaType.APPLICATION_JSON));
        var result=service.retrieve(Map.of("rawText","Skills: Java\nProjects: Messaging"),"Role\n- Java");
        assertEquals("hybrid+cross-encoder",result.mode());
        assertEquals("Messaging",result.evidence().get(0).text());
        server.verify();
    }

    @Test void failureLeavesLexicalRankingIntact() {
        var service=new ResumeRetrieval("fake",1,true);
        var server=bind(service);
        server.expect(requestTo("http://localhost:11434/api/embed")).andRespond(withServerError());
        server.expect(requestTo("http://127.0.0.1:8091/rerank"))
            .andRespond(withSuccess("{\"scores\":[]}",MediaType.APPLICATION_JSON));
        var result=service.retrieve(Map.of("rawText","Skills: Java\nProjects: Messaging"),"Messaging");
        assertEquals("bm25",result.mode());
        assertEquals("Messaging",result.evidence().get(0).text());
        server.verify();
    }

    @Test @EnabledIfEnvironmentVariable(named="RAG_TEST_PG_URL",matches=".+")
    void pgReuseAndIsolation() throws Exception {
        var index=new PassageIndex(System.getenv("RAG_TEST_PG_URL"),"resume",System.getenv("RAG_PG_PASSWORD"));
        String model=UUID.randomUUID().toString();
        var q=new double[]{1,0};
        var input=List.of("a","b","a");
        var scores=index.search(model,input,q, docs->docs.stream()
                .map(t->t.equals("a") ? q : new double[]{0,1}).toArray(double[][]::new));
        assertArrayEquals(new double[]{1,0,1},scores,1e-6);
        assertArrayEquals(new double[]{0},index.search(model,List.of("b"),q,docs->fail()),1e-6);
    }
}
