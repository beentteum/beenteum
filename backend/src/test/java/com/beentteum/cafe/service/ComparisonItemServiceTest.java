package com.beentteum.cafe.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.argThat;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.beentteum.cafe.dto.ComparisonItemResponse.Item;
import com.beentteum.cafe.repository.ComparisonItemRepository;
import com.beentteum.cafe.repository.ComparisonItemRepository.ListRow;
import com.beentteum.cafe.repository.ComparisonItemRepository.LockedCafe;
import com.beentteum.cafe.repository.ComparisonItemRepository.StoredItem;
import com.beentteum.common.exception.BusinessException;
import com.beentteum.common.exception.ErrorCode;
import java.util.List;
import java.util.Optional;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;

class ComparisonItemServiceTest {
    private final ComparisonItemRepository repository = mock(ComparisonItemRepository.class);
    private final ComparisonItemService service = new ComparisonItemService(repository);

    @Test
    void malformedIdsNeverReachDatabase() {
        for (String input : List.of("", "+1", "-1", "0", " 1", "1.2", "abc", "9223372036854775808")) {
            rejects(() -> service.list(input), ErrorCode.UNAUTHORIZED);
            rejects(() -> service.add("1", input), ErrorCode.INVALID_INPUT_VALUE);
            rejects(() -> service.remove("1", input), ErrorCode.INVALID_INPUT_VALUE);
        }
        rejects(() -> service.clear(null), ErrorCode.UNAUTHORIZED);
        verifyNoInteractions(repository);
    }

    @Test
    void missingAndInactiveUsersAreDistinguished() {
        rejects(() -> service.list("1"), ErrorCode.UNAUTHORIZED);
        rejects(() -> service.add("1", "2"), ErrorCode.UNAUTHORIZED);
        when(repository.findList(1L)).thenReturn(Optional.of(new ListRow("INACTIVE", List.of())));
        when(repository.lockUser(1L)).thenReturn(Optional.of("INACTIVE"));
        rejects(() -> service.list("1"), ErrorCode.ACCESS_DENIED);
        rejects(() -> service.clear("1"), ErrorCode.ACCESS_DENIED);
        verify(repository, never()).deleteAll(anyLong());
        verify(repository, never()).lockCafes(any());
    }

    @Test
    void listOnlyReadsOwnerSnapshot() {
        when(repository.findList(2L)).thenReturn(Optional.of(new ListRow("ACTIVE",
                List.of(new Item("12", "B"), new Item("11", "A")))));
        var result = service.list("2");
        assertThat(result.count()).isEqualTo(2);
        assertThat(result.canCompare()).isTrue();
        assertThat(result.items()).extracting(Item::cafeId).containsExactly("12", "11");
        verify(repository).findList(2L);
        verifyNoMoreInteractions(repository);
    }

    @Test
    void addsAfterCompactingAndLocksSortedUnionAfterUser() {
        activeUser();
        when(repository.findStored(1L)).thenReturn(
                List.of(new StoredItem(9L, 1), new StoredItem(6L, 2), new StoredItem(2L, 3)),
                List.of(new StoredItem(9L, 1), new StoredItem(2L, 3)));
        when(repository.lockCafes(any())).thenReturn(List.of(new LockedCafe(4L, "ACTIVE")));
        service.add("1", "04");

        var order = inOrder(repository);
        order.verify(repository).lockUser(1L);
        order.verify(repository).findStored(1L);
        order.verify(repository).lockCafes(argThat(ids -> List.copyOf(ids).equals(List.of(2L, 4L, 6L, 9L))));
        order.verify(repository).deleteInactive(1L);
        order.verify(repository).move(1L, 2L, 2);
        order.verify(repository).insert(1L, 4L, 3);
        order.verify(repository).findList(1L);
    }

    @Test
    void duplicateAtCapacitySucceedsButNewItemFails() {
        activeUser();
        when(repository.findStored(1L)).thenReturn(
                List.of(new StoredItem(9L, 1), new StoredItem(6L, 2), new StoredItem(2L, 3)));
        when(repository.lockCafes(any())).thenReturn(List.of(new LockedCafe(4L, "ACTIVE"), new LockedCafe(9L, "ACTIVE")));
        service.add("1", "9");
        rejects(() -> service.add("1", "4"), ErrorCode.COMPARISON_LIMIT_EXCEEDED);
        verify(repository, never()).insert(anyLong(), anyLong(), anyInt());
    }

    @Test
    void missingOrInactiveCafeFailsBeforeCleanup() {
        activeUser();
        rejects(() -> service.add("1", "4"), ErrorCode.RESOURCE_NOT_FOUND);
        when(repository.lockCafes(any())).thenReturn(List.of(new LockedCafe(4L, "INACTIVE")));
        rejects(() -> service.add("1", "4"), ErrorCode.RESOURCE_NOT_FOUND);
        verify(repository, never()).deleteInactive(anyLong());
    }

    @Test
    void duplicateAfterCleanupStillCompacts() {
        activeUser();
        when(repository.findStored(1L)).thenReturn(
                List.of(new StoredItem(6L, 1), new StoredItem(9L, 2)), List.of(new StoredItem(9L, 2)));
        when(repository.lockCafes(any())).thenReturn(List.of(new LockedCafe(9L, "ACTIVE")));
        service.add("1", "9");
        verify(repository).move(1L, 9L, 1);
        verify(repository, never()).insert(anyLong(), anyLong(), anyInt());
    }

    @Test
    void absentItemRemovalStillCompactsAndClearDoesNotLockCafes() {
        activeUser();
        when(repository.findStored(1L)).thenReturn(
                List.of(new StoredItem(9L, 1), new StoredItem(2L, 2)), List.of(new StoredItem(2L, 2)));
        service.remove("1", "123");
        var order = inOrder(repository);
        order.verify(repository).lockUser(1L);
        order.verify(repository).lockCafes(new TreeSet<>(List.of(2L, 9L)));
        order.verify(repository).deleteInactive(1L);
        order.verify(repository).delete(1L, 123L);
        order.verify(repository).move(1L, 2L, 1);
        assertThat(service.clear("1").items()).isEmpty();
        order.verify(repository).lockUser(1L);
        order.verify(repository).deleteAll(1L);
        verify(repository, times(1)).lockCafes(any());
    }

    private void activeUser() {
        when(repository.lockUser(1L)).thenReturn(Optional.of("ACTIVE"));
        when(repository.findList(1L)).thenReturn(Optional.of(new ListRow("ACTIVE", List.of())));
    }

    private void rejects(Runnable action, ErrorCode code) {
        assertThatThrownBy(action::run).isInstanceOfSatisfying(BusinessException.class,
                error -> assertThat(error.getErrorCode()).isEqualTo(code));
    }
}
