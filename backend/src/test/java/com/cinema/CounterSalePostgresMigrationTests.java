package com.cinema;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.HashSet;
import java.util.Set;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Verifies the V12/V13 counter-sale schema on PostgreSQL. H2 is deliberately
 * not used: the invariants rely on PostgreSQL check constraints, foreign keys
 * and the ALTER TABLE upgrade path.
 */
@Testcontainers(disabledWithoutDocker = true)
class CounterSalePostgresMigrationTests {

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("cinema_counter_sale_migration_test")
            .withUsername("cinema")
            .withPassword("cinema");

    @Test
    void upgradesThroughV13AndEnforcesCounterSaleInvariants() throws Exception {
        String url = POSTGRES.getJdbcUrl();
        String username = POSTGRES.getUsername();
        String password = POSTGRES.getPassword();

        Flyway v11 = Flyway.configure()
                .dataSource(url, username, password)
                .locations("classpath:db/migration")
                .target("11")
                .load();
        assertEquals(11, v11.migrate().migrationsExecuted);

        long showtimeId;
        try (Connection connection = DriverManager.getConnection(url, username, password);
             Statement sql = connection.createStatement()) {
            long memberUserId = insertReturningId(sql, """
                    insert into users (username, password_hash, full_name, role_id)
                    values ('migration-member', 'test-hash', 'Migration Member',
                            (select id from roles where code = 'MEMBER'))
                    returning id
                    """);
            long memberId = insertReturningId(sql, """
                    insert into members (user_id, member_code)
                    values (%d, 'MIG-MEMBER')
                    returning id
                    """.formatted(memberUserId));
            long movieId = insertReturningId(sql, """
                    insert into movies (title, duration_minutes, version, status)
                    values ('Migration movie', 120, '2D', 'NOW_SHOWING')
                    returning id
                    """);
            long roomId = insertReturningId(sql, """
                    insert into rooms (name, status)
                    values ('Migration room', 'ACTIVE')
                    returning id
                    """);
            showtimeId = insertReturningId(sql, """
                    insert into showtimes (movie_id, room_id, starts_at, ends_at, status)
                    values (%d, %d, '2027-05-01T10:00:00Z', '2027-05-01T12:00:00Z', 'SCHEDULED')
                    returning id
                    """.formatted(movieId, roomId));
            sql.executeUpdate("""
                    insert into bookings (
                        booking_code, member_id, showtime_id, status,
                        subtotal, discount_amount, points_used, total_amount
                    ) values (
                        'UPGRADE-ONLINE', %d, %d, 'PENDING_PAYMENT',
                        100000, 0, 0, 100000
                    )
                    """.formatted(memberId, showtimeId));
        }

        Flyway latest = Flyway.configure()
                .dataSource(url, username, password)
                .locations("classpath:db/migration")
                .load();
        assertEquals(2, latest.migrate().migrationsExecuted);
        latest.validate();
        assertEquals(0, latest.migrate().migrationsExecuted);

        try (Connection connection = DriverManager.getConnection(url, username, password);
             Statement sql = connection.createStatement()) {
            assertEquals(13, count(sql,
                    "select count(*) from flyway_schema_history "
                            + "where success and version is not null"));
            assertEquals("ONLINE", text(sql,
                    "select channel from bookings where booking_code = 'UPGRADE-ONLINE'"));

            assertColumn(sql, "channel", "character varying", "NO",
                    "'ONLINE'::character varying");
            assertColumn(sql, "created_by_user_id", "bigint", "YES", null);
            assertColumn(sql, "confirmed_by_user_id", "bigint", "YES", null);
            assertColumn(sql, "confirmed_at", "timestamp with time zone", "YES", null);

            assertTrue(constraintExists(sql, "ck_bookings_channel"));
            assertTrue(constraintExists(sql, "ck_bookings_sales_identity"));
            assertTrue(indexes(sql).containsAll(Set.of(
                    "ix_bookings_created_by_user",
                    "ix_bookings_channel_created_at",
                    "ix_bookings_confirmed_by_user",
                    "ix_bookings_confirmed_at")));

            long employeeId = insertReturningId(sql, """
                    insert into users (username, password_hash, full_name, role_id)
                    values ('migration-employee', 'test-hash', 'Migration Employee',
                            (select id from roles where code = 'EMPLOYEE'))
                    returning id
                    """);

            // Default value still applies to new ONLINE rows.
            sql.executeUpdate("""
                    insert into bookings (
                        booking_code, member_id, showtime_id, status, subtotal, total_amount
                    ) values (
                        'NEW-ONLINE', (select id from members where member_code = 'MIG-MEMBER'),
                        %d, 'PENDING_PAYMENT', 100000, 100000
                    )
                    """.formatted(showtimeId));
            assertEquals("ONLINE", text(sql,
                    "select channel from bookings where booking_code = 'NEW-ONLINE'"));

            // A walk-in counter sale has no member but must record the employee.
            sql.executeUpdate("""
                    insert into bookings (
                        booking_code, member_id, showtime_id, status,
                        subtotal, discount_amount, points_used, total_amount,
                        channel, created_by_user_id, confirmed_by_user_id, confirmed_at
                    ) values (
                        'COUNTER-VALID', null, %d, 'PAID',
                        100000, 0, 0, 100000,
                        'COUNTER', %d, %d, '2026-01-01T00:00:00Z'
                    )
                    """.formatted(showtimeId, employeeId, employeeId));
            assertEquals(1, count(sql,
                    "select count(*) from bookings where booking_code = 'COUNTER-VALID'"));

            assertSqlRejected(sql, """
                    insert into bookings (
                        booking_code, member_id, showtime_id, status,
                        subtotal, total_amount, channel, created_by_user_id
                    ) values ('BAD-CHANNEL', null, %d, 'PENDING_PAYMENT',
                              100000, 100000, 'KIOSK', %d)
                    """.formatted(showtimeId, employeeId));
            assertSqlRejected(sql, """
                    insert into bookings (
                        booking_code, member_id, showtime_id, status,
                        subtotal, total_amount, channel
                    ) values ('ONLINE-WITHOUT-MEMBER', null, %d, 'PENDING_PAYMENT',
                              100000, 100000, 'ONLINE')
                    """.formatted(showtimeId));
            assertSqlRejected(sql, """
                    insert into bookings (
                        booking_code, member_id, showtime_id, status,
                        subtotal, total_amount, channel
                    ) values ('COUNTER-WITHOUT-CREATOR', null, %d, 'PENDING_PAYMENT',
                              100000, 100000, 'COUNTER')
                    """.formatted(showtimeId));
            assertSqlRejected(sql, """
                    insert into bookings (
                        booking_code, member_id, showtime_id, status,
                        subtotal, total_amount, channel, created_by_user_id
                    ) values ('NULL-CHANNEL', null, %d, 'PENDING_PAYMENT',
                              100000, 100000, null, %d)
                    """.formatted(showtimeId, employeeId));
            assertSqlRejected(sql, """
                    insert into bookings (
                        booking_code, member_id, showtime_id, status,
                        subtotal, total_amount, channel, created_by_user_id
                    ) values ('BAD-CREATOR-FK', null, %d, 'PENDING_PAYMENT',
                              100000, 100000, 'COUNTER', 999999999)
                    """.formatted(showtimeId));
            assertSqlRejected(sql, """
                    insert into bookings (
                        booking_code, member_id, showtime_id, status,
                        subtotal, total_amount, channel, created_by_user_id,
                        confirmed_by_user_id
                    ) values ('BAD-CONFIRMER-FK', null, %d, 'PAID',
                              100000, 100000, 'COUNTER', %d, 999999999)
                    """.formatted(showtimeId, employeeId));
        }
    }

    private void assertColumn(Statement sql, String column, String type, String nullable,
            String defaultValue) throws Exception {
        try (ResultSet rows = sql.executeQuery("""
                select data_type, is_nullable, column_default
                from information_schema.columns
                where table_schema = 'public' and table_name = 'bookings'
                  and column_name = '%s'
                """.formatted(column))) {
            assertTrue(rows.next(), "missing column " + column);
            assertEquals(type, rows.getString("data_type"));
            assertEquals(nullable, rows.getString("is_nullable"));
            if (defaultValue != null) {
                assertEquals(defaultValue, rows.getString("column_default"));
            }
        }
    }

    private Set<String> indexes(Statement sql) throws Exception {
        Set<String> names = new HashSet<>();
        try (ResultSet rows = sql.executeQuery("""
                select indexname from pg_indexes
                where schemaname = 'public' and tablename = 'bookings'
                """)) {
            while (rows.next()) {
                names.add(rows.getString(1));
            }
        }
        return names;
    }

    private boolean constraintExists(Statement sql, String name) throws Exception {
        return count(sql, "select count(*) from pg_constraint where conname = '" + name + "'") > 0;
    }

    private long insertReturningId(Statement sql, String query) throws Exception {
        try (ResultSet rows = sql.executeQuery(query)) {
            rows.next();
            return rows.getLong(1);
        }
    }

    private void assertSqlRejected(Statement sql, String query) {
        assertThrows(SQLException.class, () -> sql.executeUpdate(query));
    }

    private String text(Statement sql, String query) throws Exception {
        try (ResultSet rows = sql.executeQuery(query)) {
            rows.next();
            return rows.getString(1);
        }
    }

    private long count(Statement sql, String query) throws Exception {
        try (ResultSet rows = sql.executeQuery(query)) {
            rows.next();
            return rows.getLong(1);
        }
    }
}
