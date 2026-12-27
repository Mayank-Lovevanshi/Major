ALTER TABLE companies
    ADD COLUMN scraping_status VARCHAR(30),
    ADD COLUMN scraping_error VARCHAR(1000),
    ADD COLUMN scraped_at TIMESTAMP NULL;
