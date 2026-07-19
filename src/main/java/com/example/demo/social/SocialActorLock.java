package com.example.demo.social;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Serializes social writes for one acting account without row-locking that
 * account's counters. The negative advisory-lock namespace is deliberately
 * disjoint from the small integer/hash keys used by database migrations.
 */
@Component
public class SocialActorLock {

    private static final String LOCK_SQL = """
            select pg_advisory_xact_lock(
                (-9223372036854775807::bigint - 1) + cast(? as bigint)
            )
            """;

    private final JdbcTemplate jdbcTemplate;

    public SocialActorLock(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public void acquire(Long userId) {
        if (userId == null || userId <= 0) {
            throw new IllegalArgumentException("User id must be positive");
        }

        jdbcTemplate.query(
                LOCK_SQL,
                statement -> statement.setLong(1, userId),
                resultSet -> null
        );
    }
}
