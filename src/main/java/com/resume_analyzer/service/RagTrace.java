package com.resume_analyzer.service;

import java.util.*;
import java.util.function.Supplier;
import org.slf4j.LoggerFactory;

/** One synchronous scoring invocation on the async worker. No input or exception text. */
final class RagTrace implements AutoCloseable {
    private static final ThreadLocal<RagTrace> ACTIVE = new ThreadLocal<>();
    private static final org.slf4j.Logger LOG = LoggerFactory.getLogger(RagTrace.class);
    private final long start = System.nanoTime();
    private final Map<String,Long> times = new LinkedHashMap<>();
    private final String run = UUID.randomUUID().toString();
    private final RagTrace previous = ACTIVE.get();
    private String candidate = "anonymous";
    String mode = "pending", store = "none", reranker = "disabled", stage = "retrieval";
    int sections, chunks, queries, semanticQueries, dimensions, cacheHits, cacheMisses, memoryReuses;
    int inputChars, contextChars, passages;
    boolean success;

    static RagTrace open(Object id) {
        var trace = new RagTrace();
        if (id instanceof String s && s.matches("CAND-[0-9]{3,6}")) trace.candidate = s;
        ACTIVE.set(trace);
        return trace;
    }

    static RagTrace current() {
        var trace = ACTIVE.get();
        return trace == null ? new RagTrace() : trace;
    }

    <T> T timed(String name, Supplier<T> action) {
        long before = System.nanoTime();
        try { return action.get(); }
        finally { times.merge(name,System.nanoTime()-before,Long::sum); }
    }

    void fallback(String component, Exception error) {
        String reason = error.getClass().getSimpleName();
        if (error instanceof org.springframework.web.client.RestClientResponseException http)
            reason += "_HTTP_" + http.getStatusCode().value();
        if (error instanceof java.sql.SQLException sql) reason += "_SQLSTATE_" + sql.getSQLState();
        if (error.getCause()!=null) reason += "_" + error.getCause().getClass().getSimpleName();
        LOG.warn("[RAG] run={} fallback={} reason={}",run,component,reason);
    }

    @Override public void close() {
        if (previous == null) ACTIVE.remove(); else ACTIVE.set(previous);
        var ms = new StringJoiner(" ");
        times.forEach((k,v)->ms.add(k+"Ms="+Math.round(v/1000.0)/1000.0));
        String reduction = inputChars==0 ? "n/a" :
                Math.round(100.0*(1.0-(double)contextChars/inputChars))+"%";
        LOG.atLevel(success ? org.slf4j.event.Level.INFO : org.slf4j.event.Level.WARN)
           .log("[RAG] run={} candidate={} status={} mode={} store={} reranker={} sections={} chunks={} "+
                "queries={} semanticQueries={} dimensions={} pgHits={} pgMisses={} memoryReuses={} "+
                "passages={} inputChars={} contextChars={} contextReduction={} {} totalMs={}",
                run,candidate,success ? "ok" : "failed_"+stage,mode,store,reranker,sections,chunks,
                queries,semanticQueries,dimensions,cacheHits,cacheMisses,memoryReuses,passages,
                inputChars,contextChars,reduction,ms,(System.nanoTime()-start)/1_000_000);
    }
}
