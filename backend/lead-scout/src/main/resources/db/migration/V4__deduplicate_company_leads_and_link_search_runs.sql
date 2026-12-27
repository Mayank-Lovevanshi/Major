UPDATE companies
SET domain = LOWER(TRIM(TRAILING '.' FROM
    CASE
        WHEN LOWER(TRIM(domain)) LIKE 'www.%' THEN SUBSTRING(TRIM(domain), 5)
        ELSE TRIM(domain)
    END))
WHERE domain IS NOT NULL;

CREATE TEMPORARY TABLE company_dedup_map (
    duplicate_id BIGINT NOT NULL PRIMARY KEY,
    canonical_id BIGINT NOT NULL
);

INSERT INTO company_dedup_map (duplicate_id, canonical_id)
SELECT duplicate_company.id, MIN(canonical_company.id)
FROM companies duplicate_company
JOIN companies canonical_company
    ON canonical_company.owner_id = duplicate_company.owner_id
    AND canonical_company.domain = duplicate_company.domain
    AND canonical_company.id < duplicate_company.id
WHERE duplicate_company.domain IS NOT NULL
GROUP BY duplicate_company.id;

CREATE TEMPORARY TABLE company_merged_profile AS
SELECT COALESCE(mapping.canonical_id, c.id) AS company_id,
    MAX(c.industry) AS industry,
    MAX(c.location) AS location,
    MAX(c.description) AS description,
    MAX(c.services) AS services,
    MAX(c.source_url) AS source_url
FROM companies c
LEFT JOIN company_dedup_map mapping ON mapping.duplicate_id = c.id
GROUP BY COALESCE(mapping.canonical_id, c.id);

UPDATE companies c
JOIN company_merged_profile profile ON profile.company_id = c.id
SET c.industry = COALESCE(c.industry, profile.industry),
    c.location = COALESCE(c.location, profile.location),
    c.description = COALESCE(c.description, profile.description),
    c.services = COALESCE(c.services, profile.services),
    c.source_url = COALESCE(c.source_url, profile.source_url);

UPDATE leads l
JOIN company_dedup_map mapping ON mapping.duplicate_id = l.company_id
SET l.company_id = mapping.canonical_id;

UPDATE rag_chunks rc
JOIN company_dedup_map mapping ON mapping.duplicate_id = rc.company_id
SET rc.company_id = mapping.canonical_id;

CREATE TEMPORARY TABLE lead_dedup_map (
    duplicate_id BIGINT NOT NULL PRIMARY KEY,
    canonical_id BIGINT NOT NULL
);

INSERT INTO lead_dedup_map (duplicate_id, canonical_id)
SELECT duplicate_lead.id,
    (SELECT candidate_lead.id
     FROM leads candidate_lead
     WHERE candidate_lead.owner_id = duplicate_lead.owner_id
       AND candidate_lead.company_id = duplicate_lead.company_id
     ORDER BY candidate_lead.updated_at DESC, candidate_lead.id ASC
     LIMIT 1)
FROM leads duplicate_lead
WHERE duplicate_lead.id <> (
    SELECT candidate_lead.id
    FROM leads candidate_lead
    WHERE candidate_lead.owner_id = duplicate_lead.owner_id
      AND candidate_lead.company_id = duplicate_lead.company_id
    ORDER BY candidate_lead.updated_at DESC, candidate_lead.id ASC
    LIMIT 1
);

CREATE TABLE search_run_leads (
    search_run_id BIGINT NOT NULL,
    lead_id BIGINT NOT NULL,
    PRIMARY KEY (search_run_id, lead_id),
    CONSTRAINT fk_search_run_leads_run FOREIGN KEY (search_run_id) REFERENCES search_runs(id),
    CONSTRAINT fk_search_run_leads_lead FOREIGN KEY (lead_id) REFERENCES leads(id)
);

INSERT INTO search_run_leads (search_run_id, lead_id)
SELECT DISTINCT source_lead.search_run_id, COALESCE(mapping.canonical_id, source_lead.id)
FROM leads source_lead
LEFT JOIN lead_dedup_map mapping ON mapping.duplicate_id = source_lead.id
WHERE source_lead.search_run_id IS NOT NULL;

UPDATE outreach_drafts d
JOIN lead_dedup_map mapping ON mapping.duplicate_id = d.lead_id
SET d.lead_id = mapping.canonical_id;

UPDATE agent_execution_logs ael
JOIN lead_dedup_map mapping ON mapping.duplicate_id = ael.lead_id
SET ael.lead_id = mapping.canonical_id;

DELETE l
FROM leads l
JOIN lead_dedup_map mapping ON mapping.duplicate_id = l.id;

DELETE c
FROM companies c
JOIN company_dedup_map mapping ON mapping.duplicate_id = c.id;

ALTER TABLE companies
    ADD CONSTRAINT uk_company_owner_domain UNIQUE (owner_id, domain);

ALTER TABLE leads
    ADD CONSTRAINT uk_lead_owner_company UNIQUE (owner_id, company_id);

ALTER TABLE leads
    DROP FOREIGN KEY fk_leads_search_run,
    DROP INDEX idx_lead_search_run,
    DROP COLUMN search_run_id;
