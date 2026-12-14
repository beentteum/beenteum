package com.beentteum.admin.report.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;

public final class AdminReportDtos {

    private AdminReportDtos() {
    }

    private static final DateTimeFormatter CODE_DATE =
            DateTimeFormatter.ofPattern("yyyyMMdd").withZone(ZoneId.of("Asia/Seoul"));

    /** 화면 표시용 제보 ID: RPT-제보일(KST)-ID */
    public static String reportCode(Instant reportedAt, long reportId) {
        return "RPT-%s-%04d".formatted(CODE_DATE.format(reportedAt), reportId);
    }

    /** 처리 상태. 화면: 정상 반영 / 검토 필요 / 집계 제외 */
    public enum ReportStatus { VALID, PENDING, EXCLUDED }

    /** 혼잡도. 화면: 여유 / 보통 / 혼잡 */
    public enum Congestion { LOW, NORMAL, HIGH }

    /** 목록 정렬. 기본은 최신 제보순 */
    public enum Sort { LATEST, OLDEST }

    /** 목록 검색 조건. from/to 는 KST 날짜(yyyy-MM-dd, 둘 다 포함) */
    public record Search(
            @Size(max = 200) String cafeName,
            @Size(max = 40) String reportId,
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            ReportStatus status,
            Congestion congestion,
            @Min(0) Integer page,
            @Min(1) @Max(100) Integer size,
            Sort sort
    ) {
        public Search {
            cafeName = cafeName == null ? "" : cafeName.strip();
            reportId = reportId == null ? "" : reportId.strip();
            page = page == null ? 0 : page;
            size = size == null ? 10 : size;
        }
    }

    /** reportCode 는 화면 표시용(RPT-제보일-ID), API 호출에는 reportId 를 쓴다 */
    public record Item(
            String reportId,
            String reportCode,
            String cafeId,
            String cafeName,
            Instant reportedAt,
            String congestion,
            String seatAvailability,
            String noiseLevel,
            String partySize,
            String status
    ) {
    }

    /** 상단 현황 카드. 조회 기간(from/to)만 적용하고 다른 필터는 적용하지 않는다 */
    public record Summary(long total, long valid, long pending, long excluded) {
    }

    public record Page(List<Item> items, int page, int size, long totalCount, Summary summary) {
    }

    /** aggregated: 혼잡도 집계에 반영되는 상태인지(VALID) */
    public record Detail(
            Item report,
            boolean aggregated,
            boolean qrVerified,
            boolean locationVerified,
            Instant authenticatedAt
    ) {
    }

    public record StatusChange(@NotNull ReportStatus status, @Size(max = 500) String reason) {
    }
}
