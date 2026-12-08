package com.example.thrivya.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Repairs the placement-group invitation-token column for databases created
 * before join links were introduced.
 *
 * This is intentionally idempotent: it can run on every application startup
 * without deleting groups or changing existing group membership.
 */
@Component
public class PlacementGroupSchemaInitializer implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(PlacementGroupSchemaInitializer.class);

    private final JdbcTemplate jdbcTemplate;

    public PlacementGroupSchemaInitializer(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public void run(ApplicationArguments args) {
        Boolean tableExists = jdbcTemplate.queryForObject(
                "SELECT to_regclass('placement_student_groups') IS NOT NULL",
                Boolean.class
        );

        if (!Boolean.TRUE.equals(tableExists)) {
            log.info("placement_student_groups table is not present yet; skipping join-token compatibility migration.");
            return;
        }

        // Add as nullable first so existing rows remain valid while they are backfilled.
        jdbcTemplate.execute(
                "ALTER TABLE placement_student_groups " +
                        "ADD COLUMN IF NOT EXISTS join_token VARCHAR(64)"
        );

        // Preserve existing non-empty tokens. Give every legacy group its own token.
        jdbcTemplate.update(
                "UPDATE placement_student_groups " +
                        "SET join_token = md5(random()::text || clock_timestamp()::text || id::text) " +
                        "WHERE join_token IS NULL OR btrim(join_token) = ''"
        );

        // Repair duplicate non-empty tokens if any were manually inserted in an older schema.
        jdbcTemplate.update(
                "WITH duplicate_tokens AS (" +
                        "  SELECT id, ROW_NUMBER() OVER (PARTITION BY join_token ORDER BY id) AS row_num " +
                        "  FROM placement_student_groups WHERE join_token IS NOT NULL" +
                        ") " +
                        "UPDATE placement_student_groups g " +
                        "SET join_token = md5(random()::text || clock_timestamp()::text || g.id::text) " +
                        "FROM duplicate_tokens d " +
                        "WHERE g.id = d.id AND d.row_num > 1"
        );

        jdbcTemplate.execute(
                "CREATE UNIQUE INDEX IF NOT EXISTS uk_placement_student_groups_join_token " +
                        "ON placement_student_groups(join_token)"
        );
        jdbcTemplate.execute(
                "ALTER TABLE placement_student_groups " +
                        "ALTER COLUMN join_token SET NOT NULL"
        );

        log.info("Placement group join-token schema check completed successfully.");
    }
}
