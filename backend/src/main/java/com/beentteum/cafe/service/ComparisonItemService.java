package com.beentteum.cafe.service;

import com.beentteum.cafe.dto.ComparisonItemResponse;
import com.beentteum.cafe.repository.ComparisonItemRepository;
import com.beentteum.cafe.repository.ComparisonItemRepository.LockedCafe;
import com.beentteum.cafe.repository.ComparisonItemRepository.StoredItem;
import com.beentteum.common.exception.BusinessException;
import com.beentteum.common.exception.ErrorCode;
import java.util.List;
import java.util.TreeSet;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ComparisonItemService {
    private static final String ACTIVE = "ACTIVE";
    private final ComparisonItemRepository repository;

    public ComparisonItemService(ComparisonItemRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public ComparisonItemResponse list(String principal) {
        return response(parseId(principal, ErrorCode.UNAUTHORIZED));
    }

    @Transactional
    public ComparisonItemResponse add(String principal, String cafeIdValue) {
        long userId = parseId(principal, ErrorCode.UNAUTHORIZED);
        long cafeId = parseId(cafeIdValue, ErrorCode.INVALID_INPUT_VALUE);
        lockActiveUser(userId);
        var cafeIds = storedCafeIds(userId);
        cafeIds.add(cafeId);
        List<LockedCafe> cafes = repository.lockCafes(cafeIds);
        if (cafes.stream().noneMatch(cafe -> cafe.cafeId() == cafeId && ACTIVE.equals(cafe.status()))) {
            throw new BusinessException(ErrorCode.RESOURCE_NOT_FOUND);
        }
        repository.deleteInactive(userId);
        List<StoredItem> items = repository.findStored(userId);
        boolean alreadyStored = items.stream().anyMatch(item -> item.cafeId() == cafeId);
        if (!alreadyStored && items.size() >= ComparisonItemResponse.MAX_COUNT) {
            throw new BusinessException(ErrorCode.COMPARISON_LIMIT_EXCEEDED);
        }
        compact(userId, items);
        if (!alreadyStored) {
            repository.insert(userId, cafeId, items.size() + 1);
        }
        return response(userId);
    }

    @Transactional
    public ComparisonItemResponse remove(String principal, String cafeIdValue) {
        long userId = parseId(principal, ErrorCode.UNAUTHORIZED);
        long cafeId = parseId(cafeIdValue, ErrorCode.INVALID_INPUT_VALUE);
        lockActiveUser(userId);
        var cafeIds = storedCafeIds(userId);
        if (!cafeIds.isEmpty()) {
            repository.lockCafes(cafeIds);
        }
        repository.deleteInactive(userId);
        repository.delete(userId, cafeId);
        compact(userId, repository.findStored(userId));
        return response(userId);
    }

    @Transactional
    public ComparisonItemResponse clear(String principal) {
        long userId = parseId(principal, ErrorCode.UNAUTHORIZED);
        lockActiveUser(userId);
        repository.deleteAll(userId);
        return ComparisonItemResponse.of(List.of());
    }

    private TreeSet<Long> storedCafeIds(long userId) {
        var ids = new TreeSet<Long>();
        repository.findStored(userId).forEach(item -> ids.add(item.cafeId()));
        return ids;
    }

    private ComparisonItemResponse response(long userId) {
        var row = repository.findList(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));
        requireActive(row.status());
        return ComparisonItemResponse.of(row.items());
    }

    private void lockActiveUser(long userId) {
        requireActive(repository.lockUser(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED)));
    }

    private void requireActive(String status) {
        if (!ACTIVE.equals(status)) {
            throw new BusinessException(ErrorCode.ACCESS_DENIED);
        }
    }

    private void compact(long userId, List<StoredItem> items) {
        // Moving toward lower positions in existing order avoids transient UNIQUE collisions.
        for (int index = 0; index < items.size(); index++) {
            var item = items.get(index);
            int position = index + 1;
            if (item.position() != position) {
                repository.move(userId, item.cafeId(), position);
            }
        }
    }

    private long parseId(String value, ErrorCode errorCode) {
        if (value == null || !value.matches("[0-9]+")) {
            throw new BusinessException(errorCode);
        }
        try {
            long id = Long.parseLong(value);
            if (id > 0) {
                return id;
            }
        } catch (NumberFormatException exception) {
            throw new BusinessException(errorCode);
        }
        throw new BusinessException(errorCode);
    }
}
