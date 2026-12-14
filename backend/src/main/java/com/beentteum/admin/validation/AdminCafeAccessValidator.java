
package com.beentteum.admin.validation;

import com.beentteum.common.exception.BusinessException;
import com.beentteum.common.exception.ErrorCode;
import com.beentteum.common.security.Role;
import com.beentteum.user.entity.User;
import com.beentteum.user.repository.UserRepository;
import org.springframework.stereotype.Component;

/**
 * 관리자 카페 관리 기능의 접근 권한 검증.
 *
 * JWT 검증 이후 현재 DB의 사용자 상태와 역할을 확인한다.
 */
@Component
public class AdminCafeAccessValidator {

    private static final String ACTIVE_STATUS = "ACTIVE";

    private final UserRepository userRepository;

    public AdminCafeAccessValidator(
            UserRepository userRepository
    ) {
        this.userRepository = userRepository;
    }

    /**
     * 현재 인증된 사용자가 활성 관리자인지 확인한다.
     *
     * @param userId JWT principal의 사용자 ID
     * @return 검증된 관리자 ID
     */
    public Long validateAdmin(String userId) {
        Long adminId = parseUserId(userId);

        User user = userRepository.findById(adminId)
                .orElseThrow(() -> new BusinessException(
                        ErrorCode.UNAUTHORIZED
                ));

        if (!ACTIVE_STATUS.equals(user.getStatus())) {
            throw new BusinessException(
                    ErrorCode.ACCESS_DENIED,
                    "비활성화된 계정은 접근할 수 없습니다."
            );
        }

        if (user.getRole() != Role.ADMIN) {
            throw new BusinessException(
                    ErrorCode.ACCESS_DENIED,
                    "관리자 권한이 필요합니다."
            );
        }

        return adminId;
    }

    /**
     * JWT principal 문자열을 DB 사용자 ID로 변환한다.
     */
    private Long parseUserId(String userId) {
        if (userId == null || userId.isBlank()) {
            throw new BusinessException(
                    ErrorCode.UNAUTHORIZED
            );
        }

        try {
            long parsedId = Long.parseLong(userId);

            if (parsedId <= 0) {
                throw new BusinessException(
                        ErrorCode.INVALID_TOKEN
                );
            }

            return parsedId;

        } catch (NumberFormatException e) {
            throw new BusinessException(
                    ErrorCode.INVALID_TOKEN
            );
        }
    }
}
