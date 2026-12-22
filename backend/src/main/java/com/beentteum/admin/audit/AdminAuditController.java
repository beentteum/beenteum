package com.beentteum.admin.audit;

import com.beentteum.admin.audit.AdminAuditDtos.Page;
import com.beentteum.admin.audit.AdminAuditDtos.Search;
import com.beentteum.admin.validation.AdminCafeAccessValidator;
import com.beentteum.common.response.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RestController;

/** 변경 이력 조회. 조회만 하므로 별도 Service 없이 Repository 를 호출한다. */
@RestController
public class AdminAuditController {

    private final AdminAuditRepository repository;
    private final AdminCafeAccessValidator accessValidator;

    public AdminAuditController(AdminAuditRepository repository, AdminCafeAccessValidator accessValidator) {
        this.repository = repository;
        this.accessValidator = accessValidator;
    }

    @GetMapping("/api/admin/audit-logs")
    @Transactional(readOnly = true)
    public ApiResponse<Page> search(@AuthenticationPrincipal String userId,
                                    @Valid @ModelAttribute Search search) {
        accessValidator.validateAdmin(userId);
        return ApiResponse.success(new Page(repository.find(search), search.page(), search.size(),
                repository.count(search), repository.summary(search),
                repository.cafeOptions(), repository.adminOptions()));
    }
}
