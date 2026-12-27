ALTER TABLE search_runs
    ADD COLUMN qualification_context_json TEXT;

ALTER TABLE leads
    ADD COLUMN scoring_model_version VARCHAR(40) NOT NULL DEFAULT 'LEGACY';

CREATE TABLE lead_qualifications (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    lead_id BIGINT NOT NULL,
    status VARCHAR(30) NOT NULL,
    score INT,
    category VARCHAR(20),
    confidence_score INT,
    scoring_model_version VARCHAR(40) NOT NULL,
    summary VARCHAR(2000),
    verified_industry VARCHAR(300),
    verified_location VARCHAR(300),
    context_json TEXT,
    evidence_json TEXT,
    breakdown_json TEXT,
    missing_information_json TEXT,
    failure_reason VARCHAR(2000),
    created_at TIMESTAMP NOT NULL,
    completed_at TIMESTAMP,
    CONSTRAINT fk_qualification_lead FOREIGN KEY (lead_id) REFERENCES leads(id)
);

CREATE INDEX idx_qualification_lead_created ON lead_qualifications(lead_id, created_at);
