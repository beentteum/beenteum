package com.beentteum.cafe.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.beentteum.BeentteumBackendApplication;
import com.beentteum.cafe.service.ComparisonItemService;
import jakarta.persistence.EntityManagerFactory;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;
import javax.sql.DataSource;
import org.aopalliance.intercept.MethodInterceptor;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.aop.framework.Advised;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.MapPropertySource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.orm.jpa.EntityManagerFactoryInfo;
import org.springframework.orm.jpa.EntityManagerHolder;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.context.support.StandardServletEnvironment;

@Tag("db")
class ComparisonItemBootTransactionTest {
    private static final String CONNECTION_ID = "SELECT pg_backend_pid(), CAST(pg_current_xact_id() AS text)";

    @Test
    void usesAutoConfiguredJpaTransactionManagerAndSharedDataSource() {
        try (var database = TestSchema.open(); var context = database.start(null)) {
            var manager = context.getBean(PlatformTransactionManager.class);
            assertThat(manager).isInstanceOf(JpaTransactionManager.class);
            var jpa = (JpaTransactionManager) manager;
            var factory = context.getBean(EntityManagerFactory.class);
            var dataSource = context.getBean(DataSource.class);
            var jdbc = context.getBean(NamedParameterJdbcTemplate.class);

            assertThat(jpa.getEntityManagerFactory()).isSameAs(factory);
            assertThat(((EntityManagerFactoryInfo) factory).getDataSource()).isSameAs(dataSource);
            assertThat(jpa.getDataSource()).isSameAs(dataSource);
            assertThat(jdbc.getJdbcTemplate().getDataSource()).isSameAs(dataSource);

            var service = context.getBean(ComparisonItemService.class);
            assertThat(service).isInstanceOf(Advised.class);
            assertThat(((Advised) service).getAdvisors()).anySatisfy(advisor ->
                    assertThat(advisor.getAdvice()).isInstanceOf(TransactionInterceptor.class));
            assertThat(jdbc.getJdbcTemplate().queryForMap("""
                    SELECT current_database() AS database_name, current_user AS user_name,
                           current_schema() AS schema_name
                    """)).containsExactlyInAnyOrderEntriesOf(Map.of(
                    "database_name", "beenteum_cafe_search_test",
                    "user_name", "beenteum_test",
                    "schema_name", database.schema));
            assertThat(database.sql.queryForList("""
                    SELECT version FROM %s
                    WHERE success AND version IS NOT NULL ORDER BY installed_rank
                    """.formatted(database.table("flyway_schema_history")), String.class))
                    .containsExactly("1", "2", "3", "4");

            // V4 region functions must belong to the isolated migration schema.
            assertThat(database.sql.queryForList("""
                    SELECT p.proname FROM pg_catalog.pg_proc p
                    JOIN pg_catalog.pg_namespace n ON n.oid = p.pronamespace
                    WHERE n.nspname = ? AND p.proname IN (
                        'beenteum_address_sido', 'beenteum_seoul_sigungu',
                        'beenteum_derive_cafe_region', 'beenteum_sync_cafe_region')
                    ORDER BY p.proname
                    """, String.class, database.schema))
                    .containsExactly("beenteum_address_sido", "beenteum_derive_cafe_region",
                            "beenteum_seoul_sigungu", "beenteum_sync_cafe_region");
            assertThat(database.sql.queryForObject("""
                    SELECT n.nspname FROM pg_catalog.pg_trigger t
                    JOIN pg_catalog.pg_class c ON c.oid = t.tgrelid
                    JOIN pg_catalog.pg_namespace cn ON cn.oid = c.relnamespace
                    JOIN pg_catalog.pg_proc p ON p.oid = t.tgfoid
                    JOIN pg_catalog.pg_namespace n ON n.oid = p.pronamespace
                    WHERE cn.nspname = ? AND c.relname = 'cafes'
                      AND t.tgname = 'trg_cafes_sync_region'
                    """, String.class, database.schema)).isEqualTo(database.schema);

            // The trigger must derive the region even with a different caller search_path.
            database.sql.execute("""
                    INSERT INTO %s (cafe_id, name, road_address, address)
                    VALUES (9001, 'Region fixture', '서울시 성동구 왕십리로', '서울시 광진구 화양동')
                    """.formatted(database.table("cafes")));
            assertThat(database.sql.queryForObject("SELECT sigungu FROM " + database.table("cafes")
                    + " WHERE cafe_id = 9001", String.class)).isEqualTo("성동구");
            try (Connection connection = database.scoped.getConnection(); var statement = connection.createStatement()) {
                connection.setAutoCommit(false);
                try {
                    statement.execute("SET LOCAL search_path TO pg_catalog");
                    statement.executeUpdate("UPDATE " + database.table("cafes")
                            + " SET road_address = '서울시 광진구 능동로' WHERE cafe_id = 9001");
                    try (var rows = statement.executeQuery("SELECT sido, sigungu FROM "
                            + database.table("cafes") + " WHERE cafe_id = 9001")) {
                        assertThat(rows.next()).isTrue();
                        assertThat(rows.getString(1)).isEqualTo("서울특별시");
                        assertThat(rows.getString(2)).isEqualTo("광진구");
                    }
                } finally {
                    connection.rollback();
                }
            } catch (SQLException exception) {
                throw new AssertionError("V4 trigger must resolve functions in its own schema", exception);
            }
        }
    }

    @Test
    void joinsSamePostgresTransactionAndRollsBackCleanupAndCompaction() {
        var observations = new ArrayList<TransactionId>();
        try (var database = TestSchema.open();
             var context = database.start((beans, method) -> {
                 observations.add(observeTransaction(beans));
                 if (method.equals("insert")) {
                     var items = database.readItems(beans.getBean(NamedParameterJdbcTemplate.class).getJdbcTemplate());
                     assertThat(items).extracting(ItemRow::cafeId).containsExactly(1L, 3L);
                     assertThat(items).extracting(ItemRow::position).containsExactly(1, 2);
                     var member = "SELECT user_id FROM " + database.table("users") + " WHERE user_id = 1";
                     var cafe = "SELECT cafe_id FROM " + database.table("cafes") + " WHERE cafe_id = 4";
                     database.assertRowLock(member + " FOR UPDATE NOWAIT", 1, true);
                     database.assertRowLock(member + " FOR KEY SHARE NOWAIT", 1, true);
                     database.assertRowLock(cafe + " FOR UPDATE NOWAIT", 4, true);
                     database.assertRowLock(cafe + " FOR SHARE NOWAIT", 4, false);
                 }
             })) {
            // DriverManagerDataSource opens independent connections with autocommit for fixtures and verification.
            database.sql.update("""
                    INSERT INTO %s (user_id, email, password_hash, role)
                    VALUES (1, 'boot-transaction@test.invalid', 'fixture', 'USER')
                    """.formatted(database.table("users")));
            database.sql.update("""
                    INSERT INTO %s (cafe_id, name)
                    SELECT id, 'Cafe ' || id FROM generate_series(1, 4) AS id
                    """.formatted(database.table("cafes")));
            database.sql.update("""
                    INSERT INTO %s (user_id, cafe_id, position, created_at)
                    SELECT 1, id, id, TIMESTAMPTZ '2026-01-01 00:00:00+00' + id * INTERVAL '1 second'
                    FROM generate_series(1, 3) AS id
                    """.formatted(database.table("comparison_items")));
            database.sql.update("UPDATE " + database.table("cafes") + " SET status = 'INACTIVE' WHERE cafe_id = 2");
            database.sql.execute("""
                    ALTER TABLE %s ADD CONSTRAINT reject_cafe_four CHECK (cafe_id <> 4)
                    """.formatted(database.table("comparison_items")));
            var before = database.readItems(database.sql);
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();

            assertThatThrownBy(() -> context.getBean(ComparisonItemService.class).add("1", "4"))
                    .isInstanceOfSatisfying(DataIntegrityViolationException.class, exception -> {
                        assertThat(exception.getMostSpecificCause()).isInstanceOfSatisfying(SQLException.class,
                                sqlException -> assertThat(sqlException.getSQLState()).isEqualTo("23514"));
                    });

            assertThat(observations).hasSize(2);
            assertThat(observations.get(1)).isEqualTo(observations.get(0));
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
            assertThat(database.readItems(database.sql)).containsExactlyElementsOf(before);
            assertThat(database.sql.queryForObject(
                    "SELECT count(*) FROM " + database.table("comparison_items") + " WHERE cafe_id = 4", Long.class)).isZero();
        }
    }

    private static TransactionId observeTransaction(ConfigurableApplicationContext context) {
        assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isTrue();
        var factory = context.getBean(EntityManagerFactory.class);
        var resource = TransactionSynchronizationManager.getResource(factory);
        assertThat(resource).isInstanceOf(EntityManagerHolder.class);
        var entityManager = ((EntityManagerHolder) resource).getEntityManager();
        assertThat(entityManager.isJoinedToTransaction()).isTrue();
        var jpaRow = (Object[]) entityManager.createNativeQuery(CONNECTION_ID).getSingleResult();
        var jpaId = new TransactionId(((Number) jpaRow[0]).intValue(), (String) jpaRow[1]);
        var jdbcId = context.getBean(NamedParameterJdbcTemplate.class).queryForObject(
                CONNECTION_ID, new MapSqlParameterSource(),
                (rs, row) -> new TransactionId(rs.getInt(1), rs.getString(2)));
        assertThat(jdbcId).isEqualTo(jpaId);
        return jpaId;
    }

    private record TransactionId(int pid, String xid) {}

    private record ItemRow(long cafeId, int position, OffsetDateTime createdAt) {}

    @FunctionalInterface
    private interface RepositoryObserver {
        void beforeCall(ConfigurableApplicationContext context, String method) throws SQLException;
    }

    private static final class TestSchema implements AutoCloseable {
        private final DriverManagerDataSource admin;
        private final DriverManagerDataSource scoped;
        private final JdbcTemplate sql;
        private final String schema;

        private TestSchema(DriverManagerDataSource admin, String schema) {
            if (!schema.matches("comparison_item_boot_[0-9a-f]{32}")) {
                throw new IllegalArgumentException("Invalid comparison item test schema");
            }
            this.admin = admin;
            this.schema = schema;
            scoped = new DriverManagerDataSource(admin.getUrl() + "?currentSchema=" + schema
                    + ",public&connectTimeout=5&socketTimeout=20", admin.getUsername(), admin.getPassword());
            sql = new JdbcTemplate(scoped);
        }

        static TestSchema open() {
            var url = requiredEnv("COMPARISON_ITEM_TEST_DB_URL");
            var user = requiredEnv("COMPARISON_ITEM_TEST_DB_USER");
            var password = requiredEnv("COMPARISON_ITEM_TEST_DB_PASSWORD");
            if (!"beenteum_test".equals(user)) {
                throw new IllegalStateException("COMPARISON_ITEM_TEST_DB_USER must be beenteum_test");
            }
            var admin = new DriverManagerDataSource(url, user, password);
            var timeouts = new Properties();
            timeouts.setProperty("connectTimeout", "5");
            timeouts.setProperty("socketTimeout", "20");
            admin.setConnectionProperties(timeouts);
            var schema = "comparison_item_boot_" + UUID.randomUUID().toString().replace("-", "");
            var database = new TestSchema(admin, schema);
            ComparisonItemPostgresTest.createVerifiedSchema(url, () -> {
                var jdbc = new JdbcTemplate(admin);
                if (!"beenteum_test".equals(jdbc.queryForObject("SELECT current_user", String.class))) {
                    throw new IllegalStateException("Connected user is not beenteum_test");
                }
                return jdbc;
            }, schema);
            return database;
        }

        private static String requiredEnv(String key) {
            var value = System.getenv(key);
            if (value == null) {
                throw new IllegalStateException(key + " must be set");
            }
            return value;
        }

        ConfigurableApplicationContext start(RepositoryObserver observer) {
            var environment = new StandardServletEnvironment();
            var sources = environment.getPropertySources();
            var names = new ArrayList<String>();
            sources.forEach(source -> names.add(source.getName()));
            names.forEach(sources::remove);
            sources.addFirst(new MapPropertySource("verifiedComparisonTestSettings", Map.ofEntries(
                    Map.entry("spring.config.location", "classpath:/application-test.yml"),
                    Map.entry("spring.datasource.url", scoped.getUrl()),
                    Map.entry("spring.datasource.username", scoped.getUsername()),
                    Map.entry("spring.datasource.password", scoped.getPassword()),
                    Map.entry("spring.flyway.url", scoped.getUrl()),
                    Map.entry("spring.flyway.user", scoped.getUsername()),
                    Map.entry("spring.flyway.password", scoped.getPassword()),
                    Map.entry("spring.flyway.enabled", "true"),
                    Map.entry("spring.flyway.schemas", schema),
                    Map.entry("spring.flyway.default-schema", schema),
                    Map.entry("spring.flyway.create-schemas", "false"),
                    Map.entry("spring.flyway.clean-disabled", "true"),
                    Map.entry("spring.jpa.hibernate.ddl-auto", "none"),
                    Map.entry("spring.sql.init.mode", "never"),
                    Map.entry("server.address", "127.0.0.1"),
                    Map.entry("server.port", "0")
            )));

            var app = new SpringApplication(BeentteumBackendApplication.class);
            app.setEnvironment(environment);
            app.setAddCommandLineProperties(false);
            if (observer != null) {
                app.addInitializers(context -> context.addBeanFactoryPostProcessor(factory ->
                        factory.addBeanPostProcessor(new BeanPostProcessor() {
                            @Override
                            public Object postProcessAfterInitialization(Object bean, String beanName) {
                                if (!(bean instanceof ComparisonItemRepository)) {
                                    return bean;
                                }
                                var proxy = new ProxyFactory(bean);
                                proxy.setProxyTargetClass(true);
                                proxy.addAdvice((MethodInterceptor) invocation -> {
                                    var method = invocation.getMethod().getName();
                                    if (method.equals("lockUser") || method.equals("insert")) {
                                        observer.beforeCall(context, method);
                                    }
                                    return invocation.proceed();
                                });
                                return proxy.getProxy();
                            }
                        })));
            }
            return app.run();
        }

        private String quotedSchema() {
            return "\"" + schema + "\"";
        }

        private String table(String name) {
            if (!name.matches("[a-z_][a-z0-9_]*")) {
                throw new IllegalArgumentException("Invalid test table name");
            }
            return quotedSchema() + ".\"" + name + "\"";
        }

        private List<ItemRow> readItems(JdbcTemplate jdbc) {
            return jdbc.query("""
                    SELECT cafe_id, position, created_at FROM %s WHERE user_id = 1 ORDER BY position
                    """.formatted(table("comparison_items")), (rs, row) ->
                    new ItemRow(rs.getLong(1), rs.getInt(2), rs.getObject(3, OffsetDateTime.class)));
        }

        void assertRowLock(String query, long expectedId, boolean expectConflict) throws SQLException {
            try (Connection connection = scoped.getConnection()) {
                connection.setAutoCommit(false);
                try (var statement = connection.createStatement()) {
                    statement.setQueryTimeout(5);
                    if (expectConflict) {
                        assertThatThrownBy(() -> {
                            try (var rows = statement.executeQuery(query)) {
                                // Consume the result so an unexpected successful lock never leaves it open.
                                rows.next();
                            }
                        }).isInstanceOfSatisfying(SQLException.class,
                                exception -> assertThat(exception.getSQLState()).isEqualTo("55P03"));
                    } else {
                        try (var rows = statement.executeQuery(query)) {
                            assertThat(rows.next()).isTrue();
                            assertThat(rows.getLong(1)).isEqualTo(expectedId);
                            assertThat(rows.next()).isFalse();
                        }
                    }
                } finally {
                    connection.rollback();
                }
            }
        }

        @Override
        public void close() {
            new JdbcTemplate(admin).execute("DROP SCHEMA " + quotedSchema() + " CASCADE");
        }
    }
}
