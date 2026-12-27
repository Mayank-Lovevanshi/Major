CREATE TABLE ai_agent_results (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    owner_id BIGINT NOT NULL,
    lead_id BIGINT NOT NULL,
    result_type VARCHAR(32) NOT NULL,
    result_version INT NOT NULL,
    prompt_version VARCHAR(40) NOT NULL,
    model VARCHAR(200),
    result_json TEXT NOT NULL,
    created_at TIMESTAMP NOT NULL,
    CONSTRAINT fk_ai_result_owner FOREIGN KEY (owner_id) REFERENCES users(id),
    CONSTRAINT fk_ai_result_lead FOREIGN KEY (lead_id) REFERENCES leads(id),
    CONSTRAINT uk_ai_result_version UNIQUE (lead_id, result_type, result_version)
);
CREATE INDEX idx_ai_result_lead_type ON ai_agent_results(lead_id, result_type);
