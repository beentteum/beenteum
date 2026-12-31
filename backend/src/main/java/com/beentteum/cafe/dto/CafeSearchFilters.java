package com.beentteum.cafe.dto;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.beentteum.admin.model.CafeOutletType;
import com.beentteum.admin.model.CafeVisitPurpose;
import com.beentteum.admin.model.CafeWifiType;
import com.beentteum.common.exception.BusinessException;
import com.beentteum.common.exception.ErrorCode;
import org.springframework.util.MultiValueMap;

public record CafeSearchFilters(String sido, String sigungu, List<CafeVisitPurpose> visitPurposes,
                                CafeWifiType wifiType, CafeOutletType outletType) {

    private static final Set<String> SEOUL_DISTRICTS = Set.of(
            "강남구", "강동구", "강북구", "강서구", "관악구", "광진구", "구로구", "금천구", "노원구",
            "도봉구", "동대문구", "동작구", "마포구", "서대문구", "서초구", "성동구", "성북구", "송파구",
            "양천구", "영등포구", "용산구", "은평구", "종로구", "중구", "중랑구");
    public static final CafeSearchFilters NONE = new CafeSearchFilters(null, null, List.of(), null, null);

    public CafeSearchFilters {
        sido = sido == null ? null : sido.strip();
        sigungu = sigungu == null ? null : sigungu.strip();
        if ((sido != null && !"서울특별시".equals(sido))
                || (sigungu != null && (sido == null || !SEOUL_DISTRICTS.contains(sigungu)))) {
            throw invalid();
        }
        if (visitPurposes.size() > CafeVisitPurpose.values().length
                || visitPurposes.stream().anyMatch(purpose -> purpose == null)
                || new HashSet<>(visitPurposes).size() != visitPurposes.size()) {
            throw invalid();
        }
        visitPurposes = List.copyOf(visitPurposes);
    }

    public static CafeSearchFilters fromParameters(MultiValueMap<String, String> params) {
        var values = params.getOrDefault("visitPurposes", List.of());
        if (values.size() > CafeVisitPurpose.values().length) {
            throw invalid();
        }
        return new CafeSearchFilters(
                single(params, "sido"), single(params, "sigungu"),
                values.stream().map(value -> enumValue(CafeVisitPurpose.class, value)).toList(),
                optionalEnum(CafeWifiType.class, single(params, "wifiType")),
                optionalEnum(CafeOutletType.class, single(params, "outletType")));
    }

    private static String single(MultiValueMap<String, String> params, String name) {
        var values = params.get(name);
        if (values == null) {
            return null;
        }
        if (values.size() != 1) {
            throw invalid();
        }
        return values.getFirst();
    }

    private static <E extends Enum<E>> E optionalEnum(Class<E> type, String value) {
        return value == null ? null : enumValue(type, value);
    }

    private static <E extends Enum<E>> E enumValue(Class<E> type, String value) {
        try {
            return Enum.valueOf(type, value);
        } catch (IllegalArgumentException exception) {
            throw invalid();
        }
    }

    private static BusinessException invalid() {
        return new BusinessException(ErrorCode.INVALID_INPUT_VALUE);
    }
}
