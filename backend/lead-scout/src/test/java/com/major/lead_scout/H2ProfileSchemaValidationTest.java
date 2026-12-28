package com.major.lead_scout;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:leadscout-h2-profile;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.datasource.driver-class-name=org.h2.Driver"
})
@ActiveProfiles("h2")
class H2ProfileSchemaValidationTest {
    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void explicitH2ProfileMigratesAndValidatesTheCurrentSchema() {
        assertTrue(jdbcTemplate.queryForObject("SELECT H2VERSION()", String.class).startsWith("2."));
        assertTrue(jdbcTemplate.queryForObject("""
                SELECT COUNT(*) = 1 FROM information_schema.columns
                WHERE table_name = 'lead_qualifications'
                  AND column_name = 'criteria_assessment_json'
                """, Boolean.class));
    }
}
