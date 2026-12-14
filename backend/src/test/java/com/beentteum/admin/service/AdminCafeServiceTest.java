package com.beentteum.admin.service;

import com.beentteum.admin.dto.*;
import com.beentteum.admin.model.*;
import com.beentteum.admin.repository.AdminCafeRepository;
import com.beentteum.admin.repository.AdminCafeAuditRepository;
import com.beentteum.audit.AuditAction;
import com.beentteum.admin.validation.*;
import com.beentteum.common.exception.BusinessException;
import com.beentteum.common.exception.ErrorCode;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AdminCafeServiceTest {
    private static final String USER = "10";
    private static final long ADMIN = 10L;
    private static final long CAFE = 20L;
    private static final String BEFORE = "{\"state\":\"before\"}";
    private static final String AFTER = "{\"state\":\"after\"}";
    private final JsonMapper mapper = JsonMapper.builder().build();
    private AdminCafeRepository repository;
    private AdminCafeAccessValidator access;
    private AdminCafeCreateValidator create;
    private AdminCafePatchMerger merger;
    private AdminCafeWriteAccessValidator writeAccess;
    private AdminCafeAuditRepository audit;
    private AdminCafeService service;

    @BeforeEach
    void setUp() {
        repository = mock(AdminCafeRepository.class);
        access = mock(AdminCafeAccessValidator.class);
        create = mock(AdminCafeCreateValidator.class);
        merger = mock(AdminCafePatchMerger.class);
        writeAccess = mock(AdminCafeWriteAccessValidator.class);
        audit = mock(AdminCafeAuditRepository.class);
        service = new AdminCafeService(repository, access, create, merger, writeAccess, audit);
        when(writeAccess.validateAndLockAdmin(USER)).thenReturn(ADMIN);
    }

    private AdminCafeCreateRequest.SpaceInfo space() {
        return new AdminCafeCreateRequest.SpaceInfo(Map.of("mon", "09:00-22:00"),
                "TABLE", 48, null, null, null, CafeNoiseLevel.QUIET, List.of(CafeVisitPurpose.STUDY));
    }

    private AdminCafeCreateRequest request(String name, AdminCafeCreateRequest.SpaceInfo space) {
        return new AdminCafeCreateRequest(name, null, "서울특별시 성동구 행당동", null, null,
                new AdminCafeCreateRequest.Location(37.561, 127.037), space);
    }

    private AdminCafeDetailResponse detail() {
        return new AdminCafeDetailResponse("20", "Old", null, "서울특별시 성동구 행당동", null, null,
                "성동구", "서울특별시", "성동구", null, new AdminCafeDetailResponse.Location(37.561, 127.037), "ACTIVE",
                CafeRegistrationStatus.NEEDS_UPDATE,
                new AdminCafeDetailResponse.SpaceInfo(mapper.readTree("{\"mon\":\"09:00-22:00\"}"),
                        "TABLE", 48, null, null, true, null, false, CafeNoiseLevel.QUIET,
                        List.of(CafeVisitPurpose.STUDY)), List.of(), null, null);
    }

    private AdminCafeListQuery query(int page, int size) {
        return new AdminCafeListQuery("", "", null, AdminCafeSort.CREATED_DESC, page, size);
    }

    private void prepareUpdate(AdminCafeCreateRequest merged) {
        when(repository.lockCafe(CAFE)).thenReturn(true);
        when(repository.findById(CAFE)).thenReturn(Optional.of(detail()));
        when(audit.snapshot(CAFE)).thenReturn(BEFORE, AFTER);
        when(merger.merge(any(AdminCafeCreateRequest.class), any(AdminCafeUpdateRequest.class))).thenReturn(merged);
        when(repository.updateCafe(CAFE, merged)).thenReturn(1);
    }

    @Test
    void summaryChecksAccessBeforeQuery() {
        var expected = new AdminCafeSummaryResponse(3, 1, 1, 1);
        when(repository.findSummary()).thenReturn(expected);
        assertEquals(expected, service.getSummary(USER));
        InOrder order = inOrder(access, repository);
        order.verify(access).validateAdmin(USER);
        order.verify(repository).findSummary();
        verifyNoInteractions(audit);
    }

    @Test
    void listCalculatesPages() {
        var q = query(0, 10);
        when(repository.countAll(q)).thenReturn(23L);
        when(repository.findAll(q)).thenReturn(List.of());
        var result = service.getCafes(USER, q);
        assertEquals(23L, result.totalElements());
        assertEquals(3L, result.totalPages());
        assertTrue(result.hasNext());
        assertEquals(0, result.page());
        assertEquals(10, result.size());
    }

    @Test
    void emptyListHasNoNextPage() {
        var q = query(0, 10);
        when(repository.findAll(q)).thenReturn(List.of());
        var result = service.getCafes(USER, q);
        assertEquals(0L, result.totalElements());
        assertEquals(0L, result.totalPages());
        assertFalse(result.hasNext());
        assertTrue(result.items().isEmpty());
    }

    @Test
    void invalidPageRejectedBeforeQuery() {
        var q = query(-1, 10);
        var ex = assertThrows(BusinessException.class, () -> service.getCafes(USER, q));
        assertEquals(ErrorCode.INVALID_INPUT_VALUE, ex.getErrorCode());
        verifyNoInteractions(repository, audit);
    }

    @Test
    void unauthorizedReadDoesNotQuery() {
        when(access.validateAdmin(USER)).thenThrow(new BusinessException(ErrorCode.ACCESS_DENIED));
        var ex = assertThrows(BusinessException.class, () -> service.getSummary(USER));
        assertEquals(ErrorCode.ACCESS_DENIED, ex.getErrorCode());
        verifyNoInteractions(repository, audit);
    }

    @Test
    void detailReturnsExistingCafe() {
        var expected = detail();
        when(repository.findById(CAFE)).thenReturn(Optional.of(expected));
        assertEquals(expected, service.getCafeDetail(USER, CAFE));
    }

    @Test
    void missingDetailReturnsNotFound() {
        when(repository.findById(CAFE)).thenReturn(Optional.empty());
        var ex = assertThrows(BusinessException.class, () -> service.getCafeDetail(USER, CAFE));
        assertEquals(ErrorCode.RESOURCE_NOT_FOUND, ex.getErrorCode());
    }

    @Test
    void invalidCafeIdRejected() {
        var ex = assertThrows(BusinessException.class, () -> service.getCafeDetail(USER, 0));
        assertEquals(ErrorCode.INVALID_INPUT_VALUE, ex.getErrorCode());
        verifyNoInteractions(repository, audit);
    }

    @Test
    void createStoresSpaceAndAuditInOrder() {
        JsonNode body = mapper.readTree("{\"name\":\"New\"}");
        var req = request("New", space());
        when(create.validateAndConvert(body)).thenReturn(req);
        when(repository.insertCafe(req)).thenReturn(CAFE);
        when(audit.snapshot(CAFE)).thenReturn(AFTER);
        assertEquals("20", service.createCafe(USER, body).cafeId());
        InOrder order = inOrder(writeAccess, create, repository, audit);
        order.verify(writeAccess).validateAndLockAdmin(USER);
        order.verify(create).validateAndConvert(body);
        order.verify(repository).insertCafe(req);
        order.verify(repository).insertSpaceInfo(CAFE, req.spaceInfo(), ADMIN);
        order.verify(audit).snapshot(CAFE);
        order.verify(audit).insertLog(ADMIN, CAFE, AuditAction.CREATE, null, AFTER);
    }

    @Test
    void createWithoutSpaceSkipsSpaceInsert() {
        var body = mapper.readTree("{\"name\":\"New\"}");
        var req = request("New", null);
        when(create.validateAndConvert(body)).thenReturn(req);
        when(repository.insertCafe(req)).thenReturn(CAFE);
        when(audit.snapshot(CAFE)).thenReturn(AFTER);
        service.createCafe(USER, body);
        verify(repository, never()).insertSpaceInfo(anyLong(), any(), anyLong());
        verify(audit).insertLog(ADMIN, CAFE, AuditAction.CREATE, null, AFTER);
    }

    @Test
    void deniedWriteDoesNotMutate() {
        when(writeAccess.validateAndLockAdmin(USER)).thenThrow(new BusinessException(ErrorCode.ACCESS_DENIED));
        assertThrows(BusinessException.class, () -> service.deleteCafe(USER, CAFE));
        verifyNoInteractions(repository, audit);
    }

    @Test
    void failedSpaceInsertDoesNotWriteAudit() {
        var body = mapper.readTree("{\"name\":\"New\"}");
        var req = request("New", space());
        when(create.validateAndConvert(body)).thenReturn(req);
        when(repository.insertCafe(req)).thenReturn(CAFE);
        doThrow(new IllegalStateException("insert failed")).when(repository).insertSpaceInfo(CAFE, req.spaceInfo(), ADMIN);
        assertThrows(IllegalStateException.class, () -> service.createCafe(USER, body));
        verifyNoInteractions(audit);
    }

    @Test
    void updateNameSkipsSpaceAndRecordsSnapshots() {
        var merged = request("New", space());
        prepareUpdate(merged);
        assertEquals("20", service.updateCafe(USER, CAFE, mapper.readTree("{\"name\":\"New\"}")).cafeId());
        InOrder order = inOrder(writeAccess, repository, audit, merger);
        order.verify(writeAccess).validateAndLockAdmin(USER);
        order.verify(repository).lockCafe(CAFE);
        order.verify(audit).snapshot(CAFE);
        order.verify(repository).findById(CAFE);
        order.verify(merger).merge(eq(request("Old", space())), any(AdminCafeUpdateRequest.class));
        order.verify(repository).updateCafe(CAFE, merged);
        order.verify(audit).snapshot(CAFE);
        order.verify(audit).insertLog(ADMIN, CAFE, AuditAction.UPDATE, BEFORE, AFTER);
        verify(repository, never()).upsertSpaceInfo(anyLong(), any(), anyLong(), anyBoolean(), anyBoolean());
    }

    @Test
    void omittedFacilityFieldsPassFalseFlags() {
        var merged = request("Old", space());
        prepareUpdate(merged);
        service.updateCafe(USER, CAFE, mapper.readTree("{\"spaceInfo\":{\"seatCount\":48}}"));
        verify(repository).upsertSpaceInfo(CAFE, merged.spaceInfo(), ADMIN, false, false);
    }

    @Test
    void explicitNullOutletPassesTrueFlag() {
        var merged = request("Old", space());
        prepareUpdate(merged);
        service.updateCafe(USER, CAFE, mapper.readTree("{\"spaceInfo\":{\"outletType\":null}}"));
        verify(repository).upsertSpaceInfo(CAFE, merged.spaceInfo(), ADMIN, true, false);
    }

    @Test
    void missingUpdateTargetDoesNotMutate() {
        when(repository.lockCafe(CAFE)).thenReturn(false);
        var ex = assertThrows(BusinessException.class, () -> service.updateCafe(USER, CAFE, mapper.readTree("{\"name\":\"New\"}")));
        assertEquals(ErrorCode.RESOURCE_NOT_FOUND, ex.getErrorCode());
        verify(repository, never()).updateCafe(anyLong(), any());
        verifyNoInteractions(audit, merger);
    }

    @Test
    void deleteLocksThenRecordsBothSnapshots() {
        when(repository.lockCafe(CAFE)).thenReturn(true);
        when(repository.softDeleteCafe(CAFE)).thenReturn(1);
        when(audit.snapshot(CAFE)).thenReturn(BEFORE, AFTER);
        service.deleteCafe(USER, CAFE);
        InOrder order = inOrder(writeAccess, repository, audit);
        order.verify(writeAccess).validateAndLockAdmin(USER);
        order.verify(repository).lockCafe(CAFE);
        order.verify(audit).snapshot(CAFE);
        order.verify(repository).softDeleteCafe(CAFE);
        order.verify(audit).snapshot(CAFE);
        order.verify(audit).insertLog(ADMIN, CAFE, AuditAction.DEACTIVATE, BEFORE, AFTER);
    }

    @Test
    void missingDeleteTargetDoesNotMutate() {
        when(repository.lockCafe(CAFE)).thenReturn(false);
        var ex = assertThrows(BusinessException.class, () -> service.deleteCafe(USER, CAFE));
        assertEquals(ErrorCode.RESOURCE_NOT_FOUND, ex.getErrorCode());
        verify(repository, never()).softDeleteCafe(anyLong());
        verifyNoInteractions(audit);
    }

    @Test
    void auditFailurePropagatesToTransactionBoundary() {
        when(repository.lockCafe(CAFE)).thenReturn(true);
        when(repository.softDeleteCafe(CAFE)).thenReturn(1);
        when(audit.snapshot(CAFE)).thenReturn(BEFORE, AFTER);
        doThrow(new IllegalStateException("audit failed")).when(audit).insertLog(ADMIN, CAFE, AuditAction.DEACTIVATE, BEFORE, AFTER);
        assertThrows(IllegalStateException.class, () -> service.deleteCafe(USER, CAFE));
    }
}
