package com.beentteum.admin.user;

import com.beentteum.admin.user.AdminUserRepository.Page;
import com.beentteum.admin.user.AdminUserRepository.Search;
import com.beentteum.admin.validation.AdminCafeAccessValidator;
import com.beentteum.common.response.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RestController;

/** 사용자 목록 조회. 권한 변경·정지는 아직 없다(조회 전용). */
@RestController
public class AdminUserController {

    private final AdminUserRepository repository;
    private final AdminCafeAccessValidator accessValidator;

    public AdminUserController(AdminUserRepository repository, AdminCafeAccessValidator accessValidator) {
        this.repository = repository;
        this.accessValidator = accessValidator;
    }

    @GetMapping("/api/admin/users")
    @Transactional(readOnly = true)
    public ApiResponse<Page> search(@AuthenticationPrincipal String userId,
                                    @Valid @ModelAttribute Search search) {
        accessValidator.validateAdmin(userId);
        return ApiResponse.success(new Page(repository.find(search), search.page(), search.size(),
                repository.count(search), repository.summary()));
    }
}
