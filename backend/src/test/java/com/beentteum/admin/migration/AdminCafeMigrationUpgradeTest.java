package com.beentteum.admin.migration;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import static org.junit.jupiter.api.Assertions.*;

/** Real staged Flyway upgrade; never changes existing migration SQL or public fixtures. */
@Tag("db")
class AdminCafeMigrationUpgradeTest {
    private static final String DB = "beenteum_cafe_search_test";
    private static final String USER = "beenteum_test";
    private static final List<String> TABLES = List.of("users", "cafes", "cafe_space_info",
            "qr_codes", "field_auth_sessions", "reports", "congestion_aggregates", "favorites",
            "admin_audit_logs", "public_data_snapshots", "user_terms_consents", "comparison_items");

    @Test
    void upgradesPopulatedV3AndPreservesLegacyData() {
        String url = required("COMPARISON_ITEM_TEST_DB_URL");
        String user = required("COMPARISON_ITEM_TEST_DB_USER");
        String password = required("COMPARISON_ITEM_TEST_DB_PASSWORD");
        if (!url.matches("jdbc:postgresql://localhost:[0-9]{1,5}/" + DB) || !USER.equals(user)) {
            throw new IllegalStateException("Use the existing local comparison test database and account");
        }
        var root = new JdbcTemplate(new DriverManagerDataSource(url, user, password));
        assertEquals(Boolean.TRUE, root.queryForObject("""
                SELECT current_database() = ? AND current_user = ? AND session_user = ?
                  AND NOT r.rolsuper AND NOT r.rolcreaterole AND NOT r.rolcreatedb
                  AND NOT r.rolreplication AND NOT r.rolbypassrls
                  AND has_database_privilege(current_user, current_database(), 'CREATE')
                  AND EXISTS (SELECT 1 FROM pg_extension e JOIN pg_namespace n ON n.oid=e.extnamespace
                              WHERE e.extname='postgis' AND n.nspname='public')
                FROM pg_roles r WHERE r.rolname=current_user
                """, Boolean.class, DB, USER, USER), "Unsafe or unprepared test DB");
        String schema = "admin_cafe_upgrade_" + UUID.randomUUID().toString().replace("-", "");
        root.execute("CREATE SCHEMA " + schema);
        try {
            String scopedUrl = url + "?currentSchema=" + schema + ",public&connectTimeout=5&socketTimeout=30";
            var sql = new JdbcTemplate(new DriverManagerDataSource(scopedUrl, user, password));
            assertEquals(schema, sql.queryForObject("SELECT current_schema()", String.class));
            var v3 = flyway(scopedUrl, user, password, schema, "3");
            assertEquals(3, v3.migrate().migrationsExecuted);
            assertHistory(sql, List.of("1", "2", "3"));
            assertEquals(0L, sql.queryForObject("""
                    SELECT count(*) FROM information_schema.columns
                    WHERE table_schema=current_schema() AND table_name='cafes' AND column_name='sido'
                    """, Long.class));
            seed(sql);
            Map<String, List<String>> columns = new LinkedHashMap<>();
            Map<String, List<String>> before = new LinkedHashMap<>();
            for (String table : TABLES) {
                var names = sql.queryForList("""
                        SELECT column_name FROM information_schema.columns
                        WHERE table_schema=current_schema() AND table_name=? ORDER BY ordinal_position
                        """, String.class, table);
                assertFalse(names.isEmpty(), table);
                columns.put(table, names);
                before.put(table, snapshot(sql, table, names));
                assertFalse(before.get(table).isEmpty(), "Missing V3 fixture: " + table);
            }
            var v4 = flyway(scopedUrl, user, password, schema, "4");
            assertEquals(1, v4.migrate().migrationsExecuted);
            assertHistory(sql, List.of("1", "2", "3", "4"));
            for (String table : TABLES) {
                assertEquals(before.get(table), snapshot(sql, table, columns.get(table)), "Legacy data changed: " + table);
            }
            assertEquals(6L, sql.queryForObject("""
                    SELECT count(*) FROM cafes WHERE registration_status='NEEDS_UPDATE'
                      AND created_at IS NULL AND updated_at IS NULL
                      AND phone_number IS NULL AND detail_address IS NULL AND sigungu_code IS NULL
                    """, Long.class));
            assertRegion(sql, 1, "성동구"); // road wins over lot
            assertRegion(sql, 2, "관악구"); // missing road, inactive cafe
            assertRegion(sql, 3, null); // explicit non-Seoul road wins
            assertRegion(sql, 4, "마포구"); // unrecognized road, valid lot
            assertRegion(sql, 5, null); // unrecognized district
            assertRegion(sql, 6, null); // both addresses absent
            assertEquals(3L, sql.queryForObject("""
                    SELECT count(*) FROM cafe_space_info WHERE single_seat_count IS NULL
                      AND double_seat_count IS NULL AND four_seat_count IS NULL AND group_seat_count IS NULL
                      AND outlet_type IS NULL AND wifi_type IS NULL AND visit_purposes IS NULL
                    """, Long.class));
            assertEquals(0L, sql.queryForObject("SELECT count(*) FROM cafe_images", Long.class));
            assertEquals(0, v4.migrate().migrationsExecuted);
            v4.validate();
            assertHistory(sql, List.of("1", "2", "3", "4"));
            for (String table : TABLES) {
                assertEquals(before.get(table), snapshot(sql, table, columns.get(table)), "Rerun changed: " + table);
            }
            long fresh = sql.queryForObject("""
                    INSERT INTO cafes(name, road_address) VALUES ('New cafe', '서울시 광진구 능동로') RETURNING cafe_id
                    """, Long.class);
            assertRegion(sql, fresh, "광진구");
            assertEquals(1L, sql.queryForObject("""
                    SELECT count(*) FROM cafes WHERE cafe_id=? AND registration_status='PENDING'
                      AND created_at IS NOT NULL AND updated_at IS NOT NULL
                    """, Long.class, fresh));
            sql.update("UPDATE cafes SET sigungu_code='11111' WHERE cafe_id=?", fresh);
            sql.update("UPDATE cafes SET road_address='서울시 서초구 서초대로' WHERE cafe_id=?", fresh);
            assertRegion(sql, fresh, "서초구");
            sql.update("UPDATE cafes SET road_address='경기도 수원시' WHERE cafe_id=?", fresh);
            assertRegion(sql, fresh, null);
            assertThrows(DataIntegrityViolationException.class, () -> sql.update(
                    "UPDATE cafes SET registration_status='INVALID' WHERE cafe_id=?", fresh));
            assertThrows(DataIntegrityViolationException.class, () -> sql.update(
                    "UPDATE cafe_space_info SET single_seat_count=41 WHERE cafe_id=1"));
            assertThrows(DataIntegrityViolationException.class, () -> sql.update(
                    "UPDATE cafe_space_info SET outlet_type='NONE' WHERE cafe_id=1"));
            assertThrows(DataIntegrityViolationException.class, () -> sql.update(
                    "UPDATE cafe_space_info SET wifi_type='OPEN' WHERE cafe_id=1"));
            assertThrows(DataIntegrityViolationException.class, () -> sql.update(
                    "UPDATE cafe_space_info SET visit_purposes='[\"INVALID\"]'::jsonb WHERE cafe_id=1"));
            sql.update("""
                    UPDATE cafe_space_info SET single_seat_count=10,double_seat_count=10,
                        four_seat_count=16,group_seat_count=4,outlet_type='PARTIAL',wifi_type='NONE',
                        visit_purposes='["STUDY","WORK"]'::jsonb WHERE cafe_id=1
                    """);
            assertEquals(1L, sql.queryForObject("""
                    SELECT count(*) FROM cafe_space_info WHERE cafe_id=1 AND seat_count=40
                        AND outlet_available IS TRUE AND wifi_available IS FALSE
                        AND outlet_type='PARTIAL' AND wifi_type='NONE'
                    """, Long.class));
            System.out.println("V3_V4_UPGRADE_PASS tables=" + TABLES.size() + " legacyCafes=6");
        } finally {
            root.execute("DROP SCHEMA " + schema + " CASCADE");
            assertEquals(0L, root.queryForObject("SELECT count(*) FROM pg_namespace WHERE nspname=?", Long.class, schema));
        }
    }

    private static Flyway flyway(String url, String user, String password, String schema, String target) {
        return Flyway.configure().dataSource(url, user, password)
                .locations("classpath:db/migration").schemas(schema).defaultSchema(schema)
                .createSchemas(false).cleanDisabled(true).baselineOnMigrate(false)
                .target(target).load();
    }

    private static void assertHistory(JdbcTemplate sql, List<String> expected) {
        assertEquals(expected, sql.queryForList("SELECT version FROM flyway_schema_history ORDER BY installed_rank", String.class));
        assertEquals(0L, sql.queryForObject("SELECT count(*) FROM flyway_schema_history WHERE NOT success", Long.class));
    }

    private static List<String> snapshot(JdbcTemplate sql, String table, List<String> names) {
        String projection = String.join(",", names.stream().map(n -> "\"" + n.replace("\"", "\"\"") + "\"").toList());
        return sql.queryForList("SELECT to_jsonb(t)::text AS row_data FROM (SELECT " + projection
                + " FROM " + table + ") t ORDER BY row_data", String.class);
    }

    private static void assertRegion(JdbcTemplate sql, long id, String district) {
        var row = sql.queryForMap("SELECT sido,sigungu,sigungu_code FROM cafes WHERE cafe_id=?", id);
        assertEquals(district == null ? null : "서울특별시", row.get("sido"));
        assertEquals(district, row.get("sigungu"));
        assertNull(row.get("sigungu_code"));
    }

    private static void seed(JdbcTemplate sql) {
        sql.update("""
                INSERT INTO users(user_id,email,password_hash,role,nickname,phone_number) VALUES
                    (1,'legacy-user@test.invalid','fixture','USER','LegacyUser','01012345678'),
                    (2,'legacy-admin@test.invalid','fixture','ADMIN','LegacyAdm','01087654321')
                """);
        sql.update("""
                INSERT INTO cafes(cafe_id,external_place_id,name,address,road_address,location,
                    admin_dong_code,commercial_area_code,status) VALUES
                    (1,'legacy1','Road priority','서울시 광진구 화양동','서울시 성동구 왕십리로',ST_SetSRID(ST_MakePoint(127.037,37.561),4326),'111','222','ACTIVE'),
                    (2,'legacy2','Inactive','서울시 관악구 봉천동',NULL,NULL,'333','444','INACTIVE'),
                    (3,'legacy3','Non Seoul','서울시 성동구 행당동','경기도 수원시',NULL,NULL,NULL,'ACTIVE'),
                    (4,'legacy4','Fallback','서울시 마포구 서교동','unknown road',NULL,NULL,NULL,'ACTIVE'),
                    (5,'legacy5','Unknown district','서울시 가상구',NULL,NULL,NULL,NULL,'ACTIVE'),
                    (6,'legacy6','Missing addresses',NULL,NULL,NULL,NULL,NULL,'ACTIVE')
                """);
        sql.queryForObject("SELECT setval(pg_get_serial_sequence('cafes','cafe_id'),6,true)", Long.class);
        sql.update("""
                INSERT INTO cafe_space_info(cafe_id,business_hours,seat_type,seat_count,outlet_available,wifi_available,noise_level,updated_by) VALUES
                    (1,'{"mon":"09:00-22:00"}'::jsonb,'TABLE',40,true,false,'QUIET',2),
                    (2,NULL,NULL,0,false,true,NULL,2),
                    (3,NULL,NULL,NULL,NULL,NULL,NULL,NULL)
                """);
        sql.update("INSERT INTO qr_codes(qr_id,cafe_id,qr_token) VALUES (1,1,'legacy-qr')");
        sql.update("INSERT INTO field_auth_sessions(session_id,user_id,cafe_id,qr_verified,location_verified) VALUES (1,1,1,true,true)");
        sql.update("INSERT INTO reports(session_id,user_id,cafe_id,congestion,party_size) VALUES (1,1,1,'NORMAL','2')");
        sql.update("INSERT INTO congestion_aggregates(cafe_id,day_of_week,hour_slot,sample_count,congestion) VALUES (1,1,10,1,'NORMAL')");
        sql.update("INSERT INTO favorites(user_id,cafe_id) VALUES (1,1),(1,2)");
        sql.update("INSERT INTO admin_audit_logs(admin_id,target_type,target_id,action,after_value) VALUES (2,'CAFE',1,'UPDATE','{}'::jsonb)");
        sql.update("INSERT INTO public_data_snapshots(source_name,data_type,spatial_key_type,spatial_key,reference_date,payload) VALUES ('fixture','fixture','GRID','grid1',DATE '2026-01-01','{}'::jsonb)");
        sql.update("INSERT INTO user_terms_consents(user_id,consent_code,terms_version,accepted,accepted_at) VALUES (1,'service','1.0',true,CURRENT_TIMESTAMP)");
        sql.update("INSERT INTO comparison_items(user_id,cafe_id,position) VALUES (1,1,1),(1,2,2),(1,3,3)");
    }

    private static String required(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) throw new IllegalStateException(name + " must be set");
        return value;
    }
}
