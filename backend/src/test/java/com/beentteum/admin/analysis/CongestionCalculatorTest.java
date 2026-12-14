package com.beentteum.admin.analysis;

import static org.assertj.core.api.Assertions.assertThat;

import com.beentteum.admin.analysis.CongestionCalculator.Report;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class CongestionCalculatorTest {

    private static final Instant REF = Instant.parse("2026-12-14T05:00:00Z"); // KST 14:00 (월)

    @Test
    void recentReportsOutweighOlderOnes() {
        // 5분 전 HIGH(1.5) > 40분·50분 전 LOW(0.5+0.5)
        assertThat(CongestionCalculator.current(List.of(report("HIGH", 5), report("LOW", 40), report("LOW", 50)), REF))
                .isEqualTo("HIGH");
    }

    @Test
    void tieGoesToTheLatestLevelAndOldOrFutureReportsAreIgnored() {
        assertThat(CongestionCalculator.current(List.of(report("LOW", 20), report("NORMAL", 17)), REF))
                .isEqualTo("NORMAL");
        assertThat(CongestionCalculator.current(List.of(report("LOW", 61), report("HIGH", -1)), REF)).isNull();
    }

    @Test
    void expectedNeedsEightSamplesOfSameWeekdayAndHour() {
        List<Report> reports = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            reports.add(new Report(1, "HIGH", Instant.parse("2026-12-07T05:10:00Z").plusSeconds(i)));
        }
        LocalDate monday = LocalDate.of(2026, 12, 14);
        assertThat(CongestionCalculator.expected(reports, monday, 14).level()).isNull();

        reports.add(new Report(1, "HIGH", Instant.parse("2026-11-30T05:20:00Z")));
        assertThat(CongestionCalculator.expected(reports, monday, 14).level()).isEqualTo("HIGH");
        assertThat(CongestionCalculator.expected(reports, monday, 15).samples()).isZero();
        assertThat(CongestionCalculator.expected(reports, monday.plusDays(1), 14).samples()).isZero();
    }

    @Test
    void regionComesFromTheAddress() {
        assertThat(AdminAnalysisService.region("서울 성동구 왕십리로 222")).isEqualTo("서울 성동구");
        assertThat(AdminAnalysisService.region("서울특별시 마포구 동교로 1")).isEqualTo("서울 마포구");
        assertThat(AdminAnalysisService.region("부산광역시 해운대구")).isEqualTo("부산광역시 해운대구");
        assertThat(AdminAnalysisService.region("주소 미상")).isNull();
        assertThat(AdminAnalysisService.region(null)).isNull();
    }

    private static Report report(String level, int minutesAgo) {
        return new Report(1, level, REF.minusSeconds(minutesAgo * 60L));
    }
}
