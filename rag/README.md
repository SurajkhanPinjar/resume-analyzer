# Resume RAG

Run commands from the resume-analyzer root. Keep your original H2 configuration. The optional PostgreSQL database holds passage vectors only. Start Ollama with mistral and nomic-embed-text available. Restart the Spring app after changing environment variables.

## Default mode

Run mvn spring-boot:run. Every submitted resume is evaluated separately. Bulleted requirements produce up to three additional queries. Children overlap by one sentence where space allows. Hits expand within the same parent section and duplicate sentences are suppressed. RAG_LIMIT defaults to six. RAG_ENABLED=false restores direct prompting. An unavailable embedding model yields bm25. A partial semantic response still reports hybrid. The generation model remains required.

## Optional local services

Use Python 3.11 or 3.12. The initial package install and model download require internet. From the root run in one terminal

    python3.11 -m venv .venv-rag
    .venv-rag/bin/python -m pip install -r rag/requirements.txt
    .venv-rag/bin/python rag/reranker.py

In another terminal, with Docker Desktop running, use a strong unique password and retain it securely for restarts.

    read -rs RAG_PG_PASSWORD
    export RAG_PG_PASSWORD
    docker compose -f rag/compose.yaml up -d
    export RAG_PG_URL=jdbc:postgresql://127.0.0.1:55432/resume
    export RAG_RERANK=true
    docker compose -f rag/compose.yaml exec vectors pg_isready -U resume
    RAG_TEST_PG_URL="$RAG_PG_URL" mvn -Djunit-jupiter.version=5.10.2 test
    mvn spring-boot:run

For IntelliJ, put RAG_PG_URL, RAG_PG_PASSWORD and RAG_RERANK in the run configuration instead. A successful cross-encoder invocation adds +cross-encoder to retrievalMode. Check database use separately after scoring

    docker compose -f rag/compose.yaml exec vectors psql -U resume -c 'SELECT count(*) FROM resume_vectors'

This is a local single-operator cache. Each query is restricted to the current resume's content hashes. Identical passages reuse embeddings, even across uploads. No resume text is stored in the vector database. Treat vectors as sensitive. They persist until deleted. Clear the cache on model replacement or when retention requires it. There is no candidate directory, tenant-level deletion or search across past applicants. Keep the local reranker on loopback. PostgreSQL errors trigger in-memory retrieval and warnings.

## Offline evaluation of saved results

    .venv-rag/bin/python rag/evaluate.py rag/sample.jsonl

The example is synthetic. For real evaluation provide redacted JSONL rows with jd, a reviewer-written reference, and score containing the returned strengths and evidence. The script runs the local Ollama judge and prints faithfulness, context recall and context precision per row. These assess retrieved evidence and strengths, not hiring accuracy or fairness. Review scores, citations and omitted evidence manually. Avoid automated rejection.
