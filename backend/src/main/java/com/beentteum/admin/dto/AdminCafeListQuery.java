
package com.beentteum.admin.dto;

import com.beentteum.admin.model.AdminCafeSort;
import com.beentteum.admin.model.CafeRegistrationStatus;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

/**
 * 관리자 카페 목록 조회 조건.
 */
public record AdminCafeListQuery(

        @Size(max = 200, message = "검색어는 200자 이하여야 합니다.")
        String q,

        @Size(max = 100, message = "지역명은 100자 이하여야 합니다.")
        String region,

        CafeRegistrationStatus registrationStatus,

        AdminCafeSort sort,

        @Min(value = 0, message = "페이지 번호는 0 이상이어야 합니다.")
        Integer page,

        @Min(value = 1, message = "페이지 크기는 1 이상이어야 합니다.")
        @Max(value = 100, message = "페이지 크기는 100 이하여야 합니다.")
        Integer size
) {
    public AdminCafeListQuery {
        q = q == null ? "" : q.strip();
        region = region == null ? "" : region.strip();

        sort = sort == null
                ? AdminCafeSort.CREATED_DESC
                : sort;

        page = page == null ? 0 : page;
        size = size == null ? 10 : size;
    }
}
