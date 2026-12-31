package com.beentteum.cafe.repository;

import java.util.UUID;

import org.flywaydb.core.Flyway;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

final class CafeV4TestSchema implements AutoCloseable {

    private static final String DATABASE = "beenteum_cafe_search_test";
    private static final String USER = "beenteum_test";
    private static final String URL = "jdbc:postgresql://localhost:5432/" + DATABASE;
    private static final String TIMEOUTS = "connectTimeout=5&socketTimeout=30";

    private final JdbcTemplate root;
    private final String schema;
    private final DriverManagerDataSource scoped;

    private CafeV4TestSchema(JdbcTemplate root, String schema, DriverManagerDataSource scoped) {
        this.root = root;
        this.schema = schema;
        this.scoped = scoped;
    }

    static CafeV4TestSchema open(String envPrefix, String schemaPrefix) {
        String url = System.getenv(envPrefix + "_TEST_DB_URL");
        String user = System.getenv(envPrefix + "_TEST_DB_USER");
        String password = System.getenv().getOrDefault(envPrefix + "_TEST_DB_PASSWORD", "");
        if (!URL.equals(url) || !USER.equals(user)) {
            throw new IllegalStateException(envPrefix + " tests require the local search test DB and beenteum_test");
        }
        var root = new JdbcTemplate(new DriverManagerDataSource(url + "?" + TIMEOUTS, user, password));
        Boolean verified = root.queryForObject("""
                SELECT current_database() = ? AND current_user = ? AND session_user = ?
                  AND NOT r.rolsuper AND NOT r.rolcreatedb AND NOT r.rolcreaterole
                  AND NOT r.rolreplication AND NOT r.rolbypassrls
                  AND has_database_privilege(current_user, current_database(), 'CREATE')
                  AND has_schema_privilege(current_user, 'public', 'USAGE')
                  AND EXISTS (SELECT 1 FROM pg_extension e JOIN pg_namespace n ON n.oid = e.extnamespace
                              WHERE e.extname = 'postgis' AND n.nspname = 'public')
                FROM pg_roles r WHERE r.rolname = current_user
                """, Boolean.class, DATABASE, USER, USER);
        if (!Boolean.TRUE.equals(verified)) {
            throw new IllegalStateException("Unsafe or unprepared local PostGIS test database");
        }

        String schema = schemaPrefix + UUID.randomUUID().toString().replace("-", "");
        var scoped = new DriverManagerDataSource(url + "?currentSchema=" + schema + ",public&" + TIMEOUTS,
                user, password);
        root.execute("CREATE SCHEMA " + schema);
        return new CafeV4TestSchema(root, schema, scoped);
    }

    void migrate() {
        if (!schema.equals(sql().queryForObject("SELECT current_schema()", String.class))) {
            throw new IllegalStateException("The test schema must be first in the search path");
        }
        var migrations = Flyway.configure().dataSource(scoped)
                .locations("classpath:db/migration").schemas(schema).defaultSchema(schema)
                .createSchemas(false).cleanDisabled(true).baselineOnMigrate(false)
                .target("4").load().migrate();
        if (migrations.migrationsExecuted != 4) {
            throw new IllegalStateException("Expected V1 through V4 on a fresh test schema");
        }
    }

    JdbcTemplate sql() {
        return new JdbcTemplate(scoped);
    }

    NamedParameterJdbcTemplate namedSql() {
        return new NamedParameterJdbcTemplate(scoped);
    }

    @Override
    public void close() {
        root.execute("DROP SCHEMA " + schema + " CASCADE");
    }
}
