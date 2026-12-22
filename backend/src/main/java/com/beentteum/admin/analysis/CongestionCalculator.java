package com.beentteum.admin.analysis;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 혼잡도 정책 계산(한 카페의 VALID 제보 기준).
 * 카페 상세(CafeDetailService)와 같은 가중치다. 예상 혼잡도는 congestion_aggregates 를 채우는 곳이
 * 아직 없어서 제보에서 직접 계산한다.
 */
final class CongestionCalculator {

    static final ZoneId KST = ZoneId.of("Asia/Seoul");
    static final int MIN_EXPECTED_SAMPLES = 8;
    static final int EXPECTED_DAYS = 28;

    record Report(long cafeId, String level, Instant at) {
    }

    /** level 은 표본이 8건 미만이면 null */
    record Expected(String level, int samples) {
    }

    private CongestionCalculator() {
    }

    /** ref 직전 60분 제보의 시간 가중 합(0~15분 1.5, 15~30분 1.0, 30~60분 0.5). 동률이면 최근 상태. 없으면 null */
    static String current(List<Report> reports, Instant ref) {
        Map<String, Double> score = new HashMap<>();
        Map<String, Instant> latest = new HashMap<>();
        for (Report report : reports) {
            long seconds = Duration.between(report.at(), ref).toSeconds();
            if (report.at().isAfter(ref) || seconds > 3600) {
                continue;
            }
            score.merge(report.level(), seconds <= 900 ? 1.5 : seconds <= 1800 ? 1.0 : 0.5, Double::sum);
            latest.merge(report.level(), report.at(), (a, b) -> a.isAfter(b) ? a : b);
        }
        return top(score, latest);
    }

    /** ref 날짜 이전 4주의 같은 요일, 같은 1시간대 */
    static Expected expected(List<Report> reports, LocalDate date, int hour) {
        Map<String, Double> count = new HashMap<>();
        Map<String, Instant> latest = new HashMap<>();
        int samples = 0;
        for (Report report : reports) {
            ZonedDateTime at = report.at().atZone(KST);
            LocalDate day = at.toLocalDate();
            if (!day.isBefore(date) || day.isBefore(date.minusDays(EXPECTED_DAYS))
                    || day.getDayOfWeek() != date.getDayOfWeek() || at.getHour() != hour) {
                continue;
            }
            samples++;
            count.merge(report.level(), 1.0, Double::sum);
            latest.merge(report.level(), report.at(), (a, b) -> a.isAfter(b) ? a : b);
        }
        return new Expected(samples >= MIN_EXPECTED_SAMPLES ? top(count, latest) : null, samples);
    }

    /** 가장 많이 나온 상태. 표본 수 제한 없는 누적 패턴용 */
    static String mostFrequent(List<Report> reports) {
        Map<String, Double> count = new HashMap<>();
        Map<String, Instant> latest = new HashMap<>();
        for (Report report : reports) {
            count.merge(report.level(), 1.0, Double::sum);
            latest.merge(report.level(), report.at(), (a, b) -> a.isAfter(b) ? a : b);
        }
        return top(count, latest);
    }

    private static String top(Map<String, Double> score, Map<String, Instant> latest) {
        return score.keySet().stream()
                .max(Comparator.<String>comparingDouble(score::get).thenComparing(latest::get))
                .orElse(null);
    }
}
