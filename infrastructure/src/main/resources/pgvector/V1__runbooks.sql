CREATE EXTENSION IF NOT EXISTS vector;
CREATE TABLE IF NOT EXISTS ai_runbooks (
    source_id text PRIMARY KEY,
    revision text NOT NULL,
    embedding vector NOT NULL
);
