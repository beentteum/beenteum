package com.beentteum.admin.support;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/** Explicit, fail-closed connection settings for the local disposable regression database. */
public final class AdminCafeTestDatabase {
    public static final String DATABASE = "beentteum_admin_cafe_regression_test";
    public static final String USER = "beenteum_admin_test";

    private AdminCafeTestDatabase() {}

    public static DriverManagerDataSource connect() {
        String url = required("ADMIN_CAFE_TEST_DB_URL");
        String user = required("ADMIN_CAFE_TEST_DB_USER");
        String password = required("ADMIN_CAFE_TEST_DB_PASSWORD");
        // No remote host, URL parameters, alternate database or privileged login.
        if (!url.matches("jdbc:postgresql://localhost:[0-9]{1,5}/" + DATABASE)
                || !USER.equals(user)) {
            throw new IllegalStateException("Use the dedicated local admin regression DB and restricted account");
        }
        var ds = new DriverManagerDataSource(url, user, password);
        var jdbc = new JdbcTemplate(ds);
        Boolean safe = jdbc.queryForObject("""
                SELECT current_database() = ? AND current_user = ? AND session_user = ?
                    AND current_schema() = 'public'
                    AND NOT r.rolsuper AND NOT r.rolcreatedb AND NOT r.rolcreaterole
                    AND NOT r.rolreplication AND NOT r.rolbypassrls
                    AND d.datdba <> r.oid
                FROM pg_roles r JOIN pg_database d ON d.datname = current_database()
                WHERE r.rolname = current_user
                """, Boolean.class, DATABASE, USER, USER);
        if (!Boolean.TRUE.equals(safe)) {
            throw new IllegalStateException("Unsafe admin regression database identity or role");
        }
        Boolean ready = jdbc.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM pg_extension WHERE extname = 'postgis')
                    AND (SELECT count(DISTINCT version) FROM public.flyway_schema_history
                         WHERE success AND version IN ('1','2','3','4')) = 4
                """, Boolean.class);
        if (!Boolean.TRUE.equals(ready)) {
            throw new IllegalStateException("Admin regression DB requires PostGIS and Flyway V1-V4");
        }
        return ds;
    }

    public static long insertCafe(JdbcTemplate jdbc, String name) {
        return jdbc.queryForObject("""
                INSERT INTO cafes (name, address, road_address, location, status,
                                   registration_status, created_at, updated_at)
                VALUES (?, '서울특별시 성동구 행당동', '서울특별시 성동구 왕십리로',
                        ST_SetSRID(ST_MakePoint(127.037, 37.561), 4326),
                        'ACTIVE', 'PENDING', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                RETURNING cafe_id
                """, Long.class, name);
    }

    private static String required(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException(name + " must be set");
        }
        return value;
    }
}
