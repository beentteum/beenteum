package com.beentteum.cafe.service;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.beentteum.cafe.dto.CafeComparisonQuery;
import com.beentteum.cafe.dto.CafeComparisonResponse;
import com.beentteum.cafe.repository.CafeComparisonRepository;
import com.beentteum.common.exception.BusinessException;
import com.beentteum.common.exception.ErrorCode;
import org.springframework.stereotype.Service;

@Service
public class CafeComparisonService {

    private final CafeComparisonRepository repository;

    public CafeComparisonService(CafeComparisonRepository repository) {
        this.repository = repository;
    }

    public CafeComparisonResponse compare(CafeComparisonQuery query) {
        List<Long> ids = validateIds(query.cafeIds());
        Double latitude = parseCoordinate(query.originLat(), 90);
        Double longitude = parseCoordinate(query.originLng(), 180);
        if ((latitude == null) != (longitude == null)) {
            throw new BusinessException(ErrorCode.INVALID_INPUT_VALUE);
        }

        var items = repository.findActiveCafes(ids, latitude, longitude).stream()
                .collect(Collectors.toMap(CafeComparisonResponse.Item::cafeId, Function.identity()));
        if (items.size() != ids.size()) {
            throw new BusinessException(ErrorCode.RESOURCE_NOT_FOUND);
        }
        return new CafeComparisonResponse(ids.stream()
                .map(id -> items.get(id.toString()))
                .toList());
    }

    private List<Long> validateIds(List<String> values) {
        if (values == null || values.size() < 2 || values.size() > 3) {
            throw new BusinessException(ErrorCode.INVALID_INPUT_VALUE);
        }

        var ids = new LinkedHashSet<Long>();
        for (String value : values) {
            if (value == null || !value.matches("[0-9]+")) {
                throw new BusinessException(ErrorCode.INVALID_INPUT_VALUE);
            }
            try {
                long id = Long.parseLong(value);
                if (id == 0 || !ids.add(id)) {
                    throw new BusinessException(ErrorCode.INVALID_INPUT_VALUE);
                }
            } catch (NumberFormatException exception) {
                throw new BusinessException(ErrorCode.INVALID_INPUT_VALUE);
            }
        }
        return List.copyOf(ids);
    }

    private Double parseCoordinate(List<String> values, int limit) {
        if (values == null) {
            return null;
        }
        if (values.size() != 1) {
            throw new BusinessException(ErrorCode.INVALID_INPUT_VALUE);
        }
        try {
            double coordinate = Double.parseDouble(values.getFirst());
            if (!Double.isFinite(coordinate) || Math.abs(coordinate) > limit) {
                throw new BusinessException(ErrorCode.INVALID_INPUT_VALUE);
            }
            return coordinate;
        } catch (NumberFormatException exception) {
            throw new BusinessException(ErrorCode.INVALID_INPUT_VALUE);
        }
    }
}
