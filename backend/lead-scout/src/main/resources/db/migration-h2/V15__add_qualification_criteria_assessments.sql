ALTER TABLE IF EXISTS lead_qualifications
    ADD COLUMN IF NOT EXISTS criteria_assessment_json TEXT;
