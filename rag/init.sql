CREATE EXTENSION IF NOT EXISTS vector;
CREATE TABLE IF NOT EXISTS resume_vectors (
    id text PRIMARY KEY,
    embedding vector NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now()
);
