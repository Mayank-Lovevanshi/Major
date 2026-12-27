ALTER TABLE search_runs
    ADD COLUMN rag_running_count INT NOT NULL DEFAULT 0,
    ADD COLUMN rag_indexing_status VARCHAR(30) NOT NULL DEFAULT 'SKIPPED';
