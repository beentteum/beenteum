package com.beentteum.admin.user;

import com.beentteum.admin.user.AdminUserRepository.Page;
import com.beentteum.admin.user.AdminUserRepository.Search;
import com.beentteum.common.response.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RestController;

/** 사용자 목록 조회. 권한 변경·정지는 아직 없다(조회 전용). */
@RestController
public class AdminUserController {

    private final AdminUserRepository repository;

    public AdminUserController(AdminUserRepository repository) {
        this.repository = repository;
    }

    @GetMapping("/api/admin/users")
    @Transactional(readOnly = true)
    public ApiResponse<Page> search(@Valid @ModelAttribute Search search) {
        return ApiResponse.success(new Page(repository.find(search), search.page(), search.size(),
                repository.count(search), repository.summary()));
    }
}
