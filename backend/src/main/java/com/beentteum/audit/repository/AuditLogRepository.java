package com.beentteum.audit.repository;

import java.sql.Types;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class AuditLogRepository {

    private final NamedParameterJdbcTemplate jdbc;

    public AuditLogRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void insert(long adminId, String targetType, long targetId, String action,
                       String beforeJson, String afterJson) {
        jdbc.update("""
                INSERT INTO admin_audit_logs (admin_id, target_type, target_id, action, before_value, after_value)
                VALUES (:adminId, :targetType, :targetId, :action, CAST(:before AS jsonb), CAST(:after AS jsonb))
                """,
                new MapSqlParameterSource()
                        .addValue("adminId", adminId)
                        .addValue("targetType", targetType)
                        .addValue("targetId", targetId)
                        .addValue("action", action)
                        .addValue("before", beforeJson, Types.VARCHAR)
                        .addValue("after", afterJson, Types.VARCHAR));
    }
}
