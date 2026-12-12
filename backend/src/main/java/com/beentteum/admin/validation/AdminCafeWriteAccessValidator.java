package com.beentteum.admin.validation;

import com.beentteum.common.exception.BusinessException;
import com.beentteum.common.exception.ErrorCode;
import java.util.Map;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Locks and revalidates the administrator before a write operation. */
@Component
public class AdminCafeWriteAccessValidator {

    private final AdminCafeAccessValidator accessValidator;
    private final NamedParameterJdbcTemplate jdbcTemplate;

    public AdminCafeWriteAccessValidator(
            AdminCafeAccessValidator accessValidator,
            NamedParameterJdbcTemplate jdbcTemplate
    ) {
        this.accessValidator = accessValidator;
        this.jdbcTemplate = jdbcTemplate;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public long validateAndLockAdmin(String userId) {
        long adminId = accessValidator.validateAdmin(userId);

        String sql = """
                SELECT role, status
                FROM users
                WHERE user_id = :adminId
                FOR UPDATE
                """;

        var rows = jdbcTemplate.query(
                sql,
                Map.of("adminId", adminId),
                (rs, rowNum) -> new AdminState(
                        rs.getString("role"),
                        rs.getString("status")
                )
        );

        if (rows.isEmpty()) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED);
        }

        AdminState state = rows.getFirst();
        if (!"ACTIVE".equals(state.status()) || !"ADMIN".equals(state.role())) {
            throw new BusinessException(
                    ErrorCode.ACCESS_DENIED,
                    "활성 관리자 계정만 카페 정보를 변경할 수 있습니다."
            );
        }

        return adminId;
    }

    private record AdminState(String role, String status) {}
}
