package com.wudjabudja.standalone;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Ensures the embedded H2 database has the default Trip Leader user (id = 1)
 * on first launch so users can immediately create trips, add travelers, take quizzes,
 * generate itineraries, and vote without any manual database setup.
 */
@Component
@Profile("standalone")
public class StandaloneDataInitializer implements ApplicationRunner {

    private final JdbcTemplate jdbcTemplate;

    public StandaloneDataInitializer(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public void run(ApplicationArguments args) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM users WHERE id = 1", Integer.class);
        if (count == null || count == 0) {
            jdbcTemplate.update(
                    "INSERT INTO users (id, email, password_hash, full_name) VALUES (?, ?, ?, ?)",
                    1L, "leader@wudjabudja.local", "not-a-real-hash", "Trip Leader"
            );
        }
        Long nextId = jdbcTemplate.queryForObject(
                "SELECT COALESCE(MAX(id), 0) + 1 FROM users", Long.class);
        if (nextId != null && nextId > 1) {
            jdbcTemplate.execute("ALTER TABLE users ALTER COLUMN id RESTART WITH " + nextId);
        }
    }
}
