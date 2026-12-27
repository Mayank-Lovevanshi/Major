ALTER TABLE search_runs
    ADD COLUMN industry VARCHAR(100),
    ADD COLUMN location VARCHAR(100),
    ADD COLUMN target_url VARCHAR(200),
    ADD COLUMN stage VARCHAR(30) NOT NULL DEFAULT 'COMPLETED',
    ADD COLUMN processed_count INT NOT NULL DEFAULT 0,
    ADD COLUMN error_message VARCHAR(2000);

ALTER TABLE leads
    ADD COLUMN search_run_id BIGINT NULL,
    ADD CONSTRAINT fk_leads_search_run FOREIGN KEY (search_run_id) REFERENCES search_runs(id);

CREATE INDEX idx_search_run_status_created ON search_runs(status, created_at);
CREATE INDEX idx_lead_search_run ON leads(search_run_id);
