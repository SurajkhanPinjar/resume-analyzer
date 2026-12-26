package com.resume_analyzer.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;
import java.time.Duration;
import java.util.*;
import java.util.regex.Pattern;

@Service
public class ResumeRetrieval {
    public record Passage(String id, String section, String text) {}
    public record Result(String mode, List<Passage> evidence) {}
    record Embeddings(double[][] embeddings) {}
    private final RestTemplate client = new RestTemplate();
    private final String model;
    private final int limit;
    private final boolean enabled;

    public ResumeRetrieval(@Value("${rag.model:nomic-embed-text}") String model,
                           @Value("${rag.limit:6}") int limit,
                           @Value("${rag.enabled:true}") boolean enabled) {
        this.model = model;
        this.limit = Math.max(1, Math.min(12, limit));
        this.enabled = enabled;
        var factory = new org.springframework.http.client.SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(2));
        factory.setReadTimeout(Duration.ofSeconds(30));
        client.setRequestFactory(factory);
    }

    private static final Pattern HEADER = Pattern.compile(
        "(?i)^((?:(?:professional|technical|work|relevant|key|personal) )?" +
        "(?:experience|skills|education|projects|certifications|summary|achievements|employment history))" +
        "(?:\\s*:\\s*(.*))?$");

    @Value("${rag.pg.url:}") private String pgUrl="";
    @Value("${rag.pg.user:resume}") private String pgUser;
    @Value("${rag.pg.password:}") private String pgPassword;
    @Value("${rag.rerank:false}") private boolean rerank;

    record Child(Passage passage, List<String> parent, int from, int to) {}

    static List<Passage> split(String raw) {
        return children(raw).stream().map(Child::passage).toList();
    }

    static List<Child> children(String raw) {
        List<Child> result = new ArrayList<>();
        String section="Overview";
        StringBuilder body=new StringBuilder();
        for (String line : raw.lines().map(String::strip).toList()) {
            var header=HEADER.matcher(line);
            if (header.matches()) {
                addSection(result,section,body.toString());
                body.setLength(0);
                section=header.group(1);
                line=Objects.toString(header.group(2),"");
            }
            body.append(' ').append(line);
        }
        addSection(result,section,body.toString());
        return result;
    }

    private static void addSection(List<Child> out,String section,String body) {
        List<String> sentences=new ArrayList<>();
        for (String part:body.strip().split("(?<=[.!?])\\s+(?=\\p{Lu}|[a-z][.)]\\s)|\\s+(?=[•▪])")) {
            String text=part.strip();
            while (text.length()>700) {
                int end=text.lastIndexOf(' ',700);
                if (end<1) end=700;
                sentences.add(text.substring(0,end));
                text=text.substring(end).strip();
            }
            if (!text.isEmpty()) sentences.add(text);
        }
        for (int i=0;i<sentences.size();) {
            int end=i+1, length=sentences.get(i).length();
            while (end<sentences.size() && length+1+sentences.get(end).length()<=700)
                length+=1+sentences.get(end++).length();
            var p=new Passage("E"+(out.size()+1),section,String.join(" ",sentences.subList(i,end)));
            out.add(new Child(p,sentences,i,end));
            if (end==sentences.size()) break;
            i=end-i>1 && sentences.get(end-1).length()+sentences.get(end).length()<700 ? end-1 : end;
        }
    }

    // Expand a hit within its section, then retain matched sentences and immediate context.
    static String compress(Child c, Set<String> query, Set<String> used) {
        var parent=c.parent();
        var keep=new TreeSet<Integer>();
        for (int i=c.from();i<c.to();i++) {
            if (Collections.disjoint(tokens(parent.get(i)),query)) continue;
            keep.add(i-1);
            keep.add(i);
            keep.add(i+1);
        }
        if (keep.isEmpty()) for (int i=c.from()-1;i<=c.to();i++) keep.add(i);
        StringJoiner text=new StringJoiner(" ");
        // Prioritize the matching child before adding neighboring sentences.
        int size=0;
        var accepted=new TreeSet<Integer>();
        for (boolean inside:List.of(true,false)) for (int i:keep) {
            if (i<0 || i>=parent.size() || inside!=(i>=c.from() && i<c.to())) continue;
            String sentence=parent.get(i);
            if (size+sentence.length()<=1000 && used.add(sentence)) {
                accepted.add(i);
                size+=sentence.length()+1;
            }
        }
        for (int i:accepted) text.add(parent.get(i));
        return text.toString();
    }

    static List<String> queries(String jd) {
        Set<String> queries=new LinkedHashSet<>();
        queries.add(jd.strip());
        var requirements=jd.lines().map(String::strip)
                .filter(t -> t.matches("^(?:[-*•]|\\d+[.)])\\s+.+"))
                .map(t -> t.replaceFirst("^\\S+\\s+","")).toList();
        int width=Math.max(1,(requirements.size()+2)/3);
        for (int i=0;i<requirements.size();i+=width)
            queries.add(String.join("; ",requirements.subList(i,Math.min(i+width,requirements.size()))));
        return List.copyOf(queries);
    }

    public Result retrieve(Map<String,Object> resume, String jd) {
        if (!enabled || !(resume.get("rawText") instanceof String raw) || raw.isBlank())
            return new Result("direct", List.of());
        var trace=RagTrace.current();
        trace.inputChars=raw.length();
        var children = trace.timed("chunk", () -> children(raw));
        trace.chunks=children.size();
        trace.sections=(int) children.stream().map(c->c.passage().section()).distinct().count();
        var docs = children.stream().map(Child::passage).toList();
        if (docs.isEmpty()) throw new IllegalArgumentException("No resume content");
        var terms = docs.stream().map(p -> tokens(p.section()+" "+p.text())).toList();
        var query = new HashSet<>(tokens(jd));
        double[] combined = new double[docs.size()];
        var searches=trace.timed("expand", () -> queries(jd));
        trace.queries=searches.size();
        boolean semantic=true;
        int completed=0;
        vectorCache.remove();
        try {
            for (String search:searches) {
                var lexical=trace.timed("bm25", () -> bm25(terms,new HashSet<>(tokens(search))));
                trace.timed("rrf", () -> { fuse(combined,lexical); return null; });
                if (semantic) try {
                    var scores=trace.timed("semantic", () -> similarities(docs,search));
                    trace.timed("rrf", () -> { fuse(combined,scores); return null; });
                    trace.semanticQueries++;
                    completed++;
                } catch (org.springframework.web.client.RestClientException | IllegalStateException ex) {
                    semantic=false;
                    trace.fallback("embedding_to_bm25",ex);
                }
            }
        } finally {
            vectorCache.remove();
        }
        String mode=completed==0 ? "bm25" : "hybrid";
        if (rerank) {
            boolean ranked=trace.timed("rerank", () -> rerank(jd,docs,combined));
            trace.reranker=ranked ? "active" : "fallback";
            if (ranked) mode+="+cross-encoder";
        }
        Set<String> used=new HashSet<>();
        List<Passage> selected = new ArrayList<>();
        Set<String> covered = new HashSet<>();
        // Greedy reranking rewards coverage of previously unseen JD terms.
        for (int attempt=0; attempt<docs.size() && selected.size()<limit; attempt++) {
            int best = -1;
            double max = -1;
            for (int i=0; i<docs.size(); i++) {
                if (combined[i] < 0) continue;
                long novel = terms.get(i).stream().distinct().filter(query::contains)
                        .filter(t -> !covered.contains(t)).count();
                double score = combined[i] + 0.0001 * Math.min(5, novel);
                if (score > max) { best = i; max = score; }
            }
            var p=docs.get(best);
            var child=children.get(best);
            var text=trace.timed("compress", () -> compress(child,query,used));
            if (!text.isBlank()) selected.add(new Passage(p.id(),p.section(),text));
            covered.addAll(terms.get(best));
            combined[best] = -1;
        }
        trace.passages=selected.size();
        trace.contextChars=selected.stream().mapToInt(v->v.text().length()).sum();
        return new Result(mode, selected);
    }

    static List<String> tokens(String text) {
        return Arrays.stream(text.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}+#.]+"))
                .map(t -> t.replaceFirst("\\.+$", "")).filter(t -> !t.isBlank()).toList();
    }

    static double[] bm25(List<List<String>> docs, Set<String> query) {
        double avg = docs.stream().mapToInt(List::size).average().orElse(1);
        double[] scores = new double[docs.size()];
        Map<String,Integer> df = new HashMap<>();
        for (var doc : docs) for (String term : new HashSet<>(doc)) df.merge(term,1,Integer::sum);
        for (int i=0; i<docs.size(); i++) {
            var doc = docs.get(i);
            Map<String,Integer> tf = new HashMap<>();
            for (String t : doc) if (query.contains(t)) tf.merge(t,1,Integer::sum);
            for (var entry : tf.entrySet()) {
                int n = df.get(entry.getKey()), freq = entry.getValue();
                double idf = Math.log(1 + (docs.size() - n + .5)/(n + .5));
                scores[i] += idf * freq * 2.2 / (freq + 1.2*(.25 + .75*doc.size()/avg));
            }
        }
        return scores;
    }

    static void fuse(double[] total, double[] scores) {
        var order = java.util.stream.IntStream.range(0, scores.length).boxed()
                .sorted(Comparator.comparingDouble((Integer i) -> scores[i]).reversed()).toList();
        int rank = 1;
        for (int j=0; j<order.size(); j++) {
            int i = order.get(j);
            if (j > 0 && scores[i] != scores[order.get(j-1)]) rank = j+1;
            if (scores[i] > 0) total[i] += 1.0/(60+rank);
        }
    }

    record Rankings(double[] scores) {}

    boolean rerank(String jd,List<Passage> docs,double[] scores) {
        var order=java.util.stream.IntStream.range(0,docs.size()).boxed()
            .sorted(Comparator.comparingDouble((Integer i)->scores[i]).reversed()).limit(24).toList();
        try {
            var response=client.postForObject("http://127.0.0.1:8091/rerank",
                Map.of("query",jd,"texts",order.stream().map(i->docs.get(i).text()).toList()),Rankings.class);
            if (response==null || response.scores()==null || response.scores().length!=order.size()
                    || !Arrays.stream(response.scores()).allMatch(v -> v>=0 && v<=1))
                throw new IllegalStateException();
            for (int i=0;i<order.size();i++)
                scores[order.get(i)]=1+response.scores()[i];
            return true;
        } catch (org.springframework.web.client.RestClientException | IllegalStateException e) {
            RagTrace.current().fallback("cross_encoder_to_fusion",e);
            return false;
        }
    }

    private final ThreadLocal<double[][]> vectorCache=new ThreadLocal<>();

    double[] similarities(List<Passage> docs,String jd) {
        double[] query=embed(List.of("search_query: "+jd))[0];
        var trace=RagTrace.current();
        trace.dimensions=query.length;
        var inputs=docs.stream().map(p->"search_document: "+p.section()+" "+p.text()).toList();
        if (!pgUrl.isBlank() && vectorCache.get()==null) {
            try {
                var scores=new PassageIndex(pgUrl,pgUser,pgPassword).search(model,inputs,query,this::embed);
                trace.store="pgvector";
                return scores;
            } catch (java.sql.SQLException e) {
                trace.fallback("pgvector_to_memory",e);
            }
        }
        if (vectorCache.get()==null) vectorCache.set(embed(inputs));
        else trace.memoryReuses+=inputs.size();
        trace.store=trace.store.equals("none") || trace.store.equals("memory") ? "memory" : "mixed";
        return Arrays.stream(vectorCache.get()).mapToDouble(v->cosine(query,v)).toArray();
    }

    private double[][] embed(List<String> inputs) {
        return RagTrace.current().timed("embed", () -> embedBatches(inputs));
    }

    private double[][] embedBatches(List<String> inputs) {
        List<double[]> vectors=new ArrayList<>();
        for (int start=0;start<inputs.size();start+=24) {
            var batch=inputs.subList(start,Math.min(start+24,inputs.size()));
            var response=client.postForObject("http://localhost:11434/api/embed",
                    Map.of("model",model,"input",batch),Embeddings.class);
            if (response==null || response.embeddings()==null || response.embeddings().length!=batch.size())
                throw new IllegalStateException("Invalid embedding count");
            for (double[] v:response.embeddings()) {
                if (v==null || v.length==0) throw new IllegalStateException("Empty vector");
                cosine(v,v);
                vectors.add(v);
            }
        }
        return vectors.toArray(double[][]::new);
    }

    static double cosine(double[] a, double[] b) {
        if (a.length!=b.length) throw new IllegalStateException("Incompatible vectors");
        double dot=0, x=0, y=0;
        for (int i=0; i<a.length; i++) { dot+=a[i]*b[i]; x+=a[i]*a[i]; y+=b[i]*b[i]; }
        double value = dot/Math.sqrt(x*y);
        if (!Double.isFinite(value)) throw new IllegalStateException("Invalid vector");
        return value;
    }
}
