package com.beentteum.admin.analysis;

import static com.beentteum.admin.analysis.CongestionCalculator.EXPECTED_DAYS;
import static com.beentteum.admin.analysis.CongestionCalculator.KST;

import com.beentteum.admin.analysis.AdminAnalysisDtos.CafeState;
import com.beentteum.admin.analysis.AdminAnalysisDtos.Detail;
import com.beentteum.admin.analysis.AdminAnalysisDtos.Hour;
import com.beentteum.admin.analysis.AdminAnalysisDtos.Level;
import com.beentteum.admin.analysis.AdminAnalysisDtos.Option;
import com.beentteum.admin.analysis.AdminAnalysisDtos.Page;
import com.beentteum.admin.analysis.AdminAnalysisDtos.Search;
import com.beentteum.admin.analysis.AdminAnalysisDtos.Weekday;
import com.beentteum.admin.analysis.AdminAnalysisRepository.Cafe;
import com.beentteum.admin.analysis.CongestionCalculator.Expected;
import com.beentteum.admin.analysis.CongestionCalculator.Report;
import com.beentteum.common.exception.BusinessException;
import com.beentteum.common.exception.ErrorCode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class AdminAnalysisService {

    // 시간대별 차트 범위(와이어프레임 09:00~18:00)
    private static final int FIRST_HOUR = 9;
    private static final int LAST_HOUR = 18;

    private final AdminAnalysisRepository repository;

    public AdminAnalysisService(AdminAnalysisRepository repository) {
        this.repository = repository;
    }

    public Page cafes(Search search) {
        ZonedDateTime ref = reference(search.date(), search.hour());
        Map<Long, List<Report>> reports = reports(ref.toLocalDate(), ref.toInstant());
        List<Cafe> cafes = repository.activeCafes();
        String keyword = search.q().toLowerCase();
        List<CafeState> states = cafes.stream()
                .filter(cafe -> cafe.name().toLowerCase().contains(keyword))
                .filter(cafe -> search.region().isEmpty() || search.region().equals(region(cafe.address())))
                .map(cafe -> state(cafe, reports.getOrDefault(cafe.id(), List.of()), ref))
                .filter(state -> matches(state, search.level()))
                .sorted(Comparator.comparing(CafeState::lastReportedAt,
                        Comparator.nullsLast(Comparator.<Instant>reverseOrder())))
                .toList();
        List<CafeState> items = states.stream()
                .skip((long) search.page() * search.size()).limit(search.size()).toList();
        List<Option> options = cafes.stream()
                .map(cafe -> new Option(Long.toString(cafe.id()), cafe.name(), region(cafe.address()))).toList();
        List<String> regions = options.stream().map(Option::region).filter(Objects::nonNull)
                .distinct().sorted().toList();
        return new Page(ref.toInstant(), items, search.page(), search.size(), states.size(), options, regions);
    }

    public Detail cafe(long cafeId, Search search) {
        ZonedDateTime ref = reference(search.date(), search.hour());
        LocalDate date = ref.toLocalDate();
        Cafe cafe = repository.activeCafes().stream().filter(c -> c.id() == cafeId).findFirst()
                .orElseThrow(() -> new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "카페를 찾을 수 없습니다."));
        Instant now = Instant.now();
        Instant chartEnd = date.atTime(LAST_HOUR, 0).atZone(KST).toInstant();
        List<Report> own = reports(date, chartEnd.isAfter(ref.toInstant()) ? chartEnd : ref.toInstant())
                .getOrDefault(cafeId, List.of());
        List<Report> untilRef = own.stream().filter(r -> !r.at().isAfter(ref.toInstant())).toList();

        List<Hour> hourly = IntStream.rangeClosed(FIRST_HOUR, LAST_HOUR).mapToObj(hour -> {
            Instant at = date.atTime(hour, 0).atZone(KST).toInstant();
            return new Hour(hour, at.isAfter(now) ? null : CongestionCalculator.current(own, at),
                    CongestionCalculator.expected(own, date, hour).level());
        }).toList();
        List<Weekday> weekdays = IntStream.rangeClosed(1, 7).mapToObj(day -> {
            List<Report> sameDay = untilRef.stream()
                    .filter(r -> r.at().atZone(KST).getDayOfWeek().getValue() == day).toList();
            return new Weekday(day, CongestionCalculator.mostFrequent(sameDay), sameDay.size());
        }).toList();
        return new Detail(ref.toInstant(), state(cafe, untilRef, ref), hourly, weekdays);
    }

    private static final Pattern REGION = Pattern.compile("^(\\S+)\\s+(\\S+[구군])(\\s|$)");

    /** 주소의 "시·도 자치구". 확인할 수 없으면 null */
    // shortcut: 주소 문자열에서 읽는다, V4 의 sido/sigungu 가 dev 에 들어오면 그 컬럼으로 바꿄
    static String region(String address) {
        if (address == null) {
            return null;
        }
        Matcher match = REGION.matcher(address.strip());
        if (!match.find()) {
            return null;
        }
        String city = match.group(1).replace("특별시", "").replaceAll("^서울시$", "서울");
        return city + " " + match.group(2);
    }

    private static ZonedDateTime reference(LocalDate date, Integer hour) {
        ZonedDateTime now = ZonedDateTime.now(KST);
        if (date == null && hour == null) {
            return now;
        }
        LocalDate day = date == null ? now.toLocalDate() : date;
        return day.atTime(hour == null ? now.getHour() : hour, 0).atZone(KST);
    }

    private Map<Long, List<Report>> reports(LocalDate date, Instant until) {
        Instant after = date.minusDays(EXPECTED_DAYS).atStartOfDay(KST).toInstant();
        return repository.validReports(after, until).stream().collect(Collectors.groupingBy(Report::cafeId));
    }

    private static CafeState state(Cafe cafe, List<Report> reports, ZonedDateTime ref) {
        List<Report> past = reports.stream().filter(r -> !r.at().isAfter(ref.toInstant())).toList();
        Expected expected = CongestionCalculator.expected(past, ref.toLocalDate(), ref.getHour());
        return new CafeState(Long.toString(cafe.id()), cafe.name(), cafe.address(),
                CongestionCalculator.current(past, ref.toInstant()), expected.level(), expected.samples(),
                past.stream().map(Report::at).max(Comparator.naturalOrder()).orElse(null));
    }

    private static boolean matches(CafeState state, Level level) {
        if (level == null) {
            return true;
        }
        if (level == Level.NONE) {
            return state.current() == null && state.expected() == null;
        }
        return level.name().equals(state.current());
    }
}
