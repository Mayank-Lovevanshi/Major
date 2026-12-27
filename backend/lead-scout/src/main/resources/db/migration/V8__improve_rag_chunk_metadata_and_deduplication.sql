ALTER TABLE rag_chunks
    ADD COLUMN content_hash VARCHAR(64) NULL,
    ADD COLUMN extracted_at TIMESTAMP NULL,
    ADD COLUMN embedding_model VARCHAR(300) NULL;

ALTER TABLE rag_chunks
    MODIFY COLUMN source_url VARCHAR(1000) NOT NULL;

ALTER TABLE rag_chunks
    MODIFY COLUMN chunk_hash VARCHAR(64) NULL;

DELETE FROM rag_chunks
WHERE id NOT IN (
    SELECT id
    FROM (
        SELECT MIN(id) AS id
        FROM rag_chunks
        WHERE chunk_hash IS NOT NULL AND embedding_profile IS NOT NULL
        GROUP BY company_id, embedding_profile, chunk_hash
    ) AS unique_chunks
)
AND chunk_hash IS NOT NULL
AND embedding_profile IS NOT NULL;

CREATE UNIQUE INDEX uk_rag_company_profile_hash
    ON rag_chunks(company_id, embedding_profile, chunk_hash);
