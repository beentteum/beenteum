package com.beentteum.admin.audit;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import tools.jackson.databind.JsonNode;

public final class AdminAuditDtos {

    private AdminAuditDtos() {
    }

    /** CAFE_INFO 는 카페와 공간 정보 변경을 함께 본다 */
    public enum Type { CAFE_INFO, REPORT }

    /** 목록 정렬. 기본은 최근 변경순 */
    public enum Sort { LATEST, OLDEST }

    public record Search(
            Type type,
            Long cafeId,
            Long adminId,
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @Size(max = 100) String q,
            @Min(0) Integer page,
            @Min(1) @Max(100) Integer size,
            Sort sort
    ) {
        public Search {
            q = q == null ? "" : q.strip();
            page = page == null ? 0 : page;
            size = size == null ? 10 : size;
        }
    }

    public record Item(
            String logId,
            Instant changedAt,
            String adminName,
            String targetType,
            String targetName,
            String targetCode,
            String action,
            JsonNode before,
            JsonNode after
    ) {
    }

    public record Summary(long total, long cafeInfo, long report, Instant lastChangedAt) {
    }

    public record Option(String id, String name) {
    }

    public record Page(List<Item> items, int page, int size, long totalCount, Summary summary,
                       List<Option> cafes, List<Option> admins) {
    }
}
