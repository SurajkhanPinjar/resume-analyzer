package com.resume_analyzer.service;

import java.util.*;
import java.sql.*;
import java.security.MessageDigest;
import java.nio.charset.StandardCharsets;
import java.util.function.Function;

/** Content-addressed cache. No text or candidate identifiers are stored.
 * Only the submitted document's ordered child IDs participate in search. */
final class PassageIndex {
    private final String url, user, password;

    PassageIndex(String url, String user, String password) {
        this.url=url;
        this.user=user;
        this.password=password;
    }

    static String key(String model, String input) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest((model+"\0"+input).getBytes(StandardCharsets.UTF_8)));
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    double[] search(String model, List<String> texts, double[] query,
                    Function<List<String>,double[][]> embed) throws SQLException {
        var keys = texts.stream().map(t -> key(model,t)).toArray(String[]::new);
        Properties props = new Properties();
        props.setProperty("user",user);
        props.setProperty("password",password);
        props.setProperty("connectTimeout","3");
        props.setProperty("socketTimeout","15");
        try (var db=DriverManager.getConnection(url,props)) {
            var ids=db.createArrayOf("text",keys);
            var missing=new TreeMap<String,String>();
            for (int i=0;i<keys.length;i++) missing.put(keys[i],texts.get(i));
            int unique=missing.size();
            try (var ps=db.prepareStatement("SELECT id FROM resume_vectors WHERE id=ANY(?)")) {
                ps.setArray(1,ids);
                try (var rs=ps.executeQuery()) {
                    while (rs.next()) missing.remove(rs.getString(1));
                }
            }
            var trace = RagTrace.current();
            trace.cacheHits += unique - missing.size();
            trace.cacheMisses += missing.size();
            if (!missing.isEmpty()) {
                var vectors=embed.apply(List.copyOf(missing.values()));
                try (var ps=db.prepareStatement(
                        "INSERT INTO resume_vectors(id,embedding) VALUES (?,?::vector) ON CONFLICT DO NOTHING")) {
                    int i=0;
                    for (var id:missing.keySet()) {
                        var v=vectors[i++];
                        ResumeRetrieval.cosine(query,v);
                        ps.setString(1,id);
                        ps.setString(2,Arrays.toString(v));
                        ps.addBatch();
                    }
                    ps.executeBatch();
                }
            }
            try (var ps=db.prepareStatement("""
                SELECT 1-(v.embedding <=> ?::vector)
                FROM unnest(?::text[]) WITH ORDINALITY AS d(id,pos)
                JOIN resume_vectors v ON v.id=d.id ORDER BY d.pos
                """)) {
                ps.setString(1,Arrays.toString(query));
                ps.setArray(2,ids);
                double[] result=new double[keys.length];
                int i=0;
                try (var rs=ps.executeQuery()) {
                    while (rs.next()) {
                        double value=rs.getDouble(1);
                        if (rs.wasNull() || !Double.isFinite(value)) throw new SQLException("Invalid distance");
                        result[i++]=value;
                    }
                }
                if (i!=keys.length) throw new SQLException("Incomplete index");
                return result;
            }
        }
    }
}
