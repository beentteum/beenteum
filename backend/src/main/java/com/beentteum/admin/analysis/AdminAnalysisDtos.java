package com.beentteum.admin.analysis;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;

public final class AdminAnalysisDtos {

    private AdminAnalysisDtos() {
    }

    /** 목록 필터. NONE = 정보 부족(현재·예상 모두 없음) */
    public enum Level { LOW, NORMAL, HIGH, NONE }

    /** date/hour 가 없으면 지금 시각 기준 */
    public record Search(
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @Min(0) @Max(23) Integer hour,
            @Size(max = 200) String q,
            @Size(max = 50) String region,
            Level level,
            @Min(0) Integer page,
            @Min(1) @Max(100) Integer size
    ) {
        public Search {
            q = q == null ? "" : q.strip();
            region = region == null ? "" : region.strip();
            page = page == null ? 0 : page;
            size = size == null ? 10 : size;
        }
    }

    public record CafeState(
            String cafeId,
            String name,
            String address,
            String current,
            String expected,
            int sampleCount,
            Instant lastReportedAt
    ) {
    }

    public record Option(String cafeId, String name, String region) {
    }

    public record Page(Instant at, List<CafeState> items, int page, int size, long totalCount, List<Option> cafes,
                       List<String> regions) {
    }

    public record Hour(int hour, String current, String expected) {
    }

    /** day: 1(월) ~ 7(일) */
    public record Weekday(int day, String level, int count) {
    }

    public record Detail(Instant at, CafeState cafe, List<Hour> hourly, List<Weekday> weekdays) {
    }
}
