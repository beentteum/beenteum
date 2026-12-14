package com.beentteum.admin.repository;

import com.beentteum.admin.dto.AdminCafeCreateRequest;
import com.beentteum.admin.dto.AdminCafeCreateRequest.Location;
import com.beentteum.admin.dto.AdminCafeCreateRequest.SeatComposition;
import com.beentteum.admin.dto.AdminCafeCreateRequest.SpaceInfo;
import com.beentteum.admin.dto.AdminCafeListQuery;
import com.beentteum.admin.dto.AdminCafeListResponse;
import com.beentteum.admin.model.*;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.DefaultTransactionDefinition;
import tools.jackson.databind.json.JsonMapper;
import static org.junit.jupiter.api.Assertions.*;

@Tag("db")
class AdminCafeRepositoryPostgisTest {
    private static final String DB = "beentteum_admin_cafe_test";
    private JdbcTemplate jdbc;
    private AdminCafeRepository repository;
    private DataSourceTransactionManager transactionManager;
    private TransactionStatus transaction;
    private String prefix;

    @BeforeEach
    void setUp() {
        String password = System.getenv("ADMIN_CAFE_TEST_DB_PASSWORD");
        assertNotNull(password, "Set ADMIN_CAFE_TEST_DB_PASSWORD first");
        assertFalse(password.isBlank());
        var ds = new DriverManagerDataSource(
                "jdbc:postgresql://localhost:5432/" + DB, "postgres", password);
        jdbc = new JdbcTemplate(ds);
        assertEquals(DB, jdbc.queryForObject("SELECT current_database()", String.class));
        repository = new AdminCafeRepository(new NamedParameterJdbcTemplate(ds),
                JsonMapper.builder().build());
        transactionManager = new DataSourceTransactionManager(ds);
        transaction = transactionManager.getTransaction(new DefaultTransactionDefinition());
        prefix = "AdminTest-" + UUID.randomUUID() + "-";
    }

    @AfterEach
    void tearDown() {
        if (transaction != null && !transaction.isCompleted()) {
            transactionManager.rollback(transaction);
        }
    }

    private long admin() {
        return jdbc.queryForObject("""
                INSERT INTO users(email,password_hash,role,status)
                VALUES (?, 'test-only', 'ADMIN', 'ACTIVE') RETURNING user_id
                """, Long.class, prefix + "admin@example.com");
    }

    private SpaceInfo space(CafeOutletType outlet, CafeWifiType wifi) {
        return new SpaceInfo(Map.of("mon", "09:00-22:00"), "TABLE", 48,
                new SeatComposition(16,16,12,4), outlet, wifi,
                CafeNoiseLevel.QUIET, List.of(CafeVisitPurpose.STUDY, CafeVisitPurpose.WORK));
    }

    private AdminCafeCreateRequest request(String suffix, SpaceInfo space) {
        return new AdminCafeCreateRequest(prefix + suffix, "02-1234-5678",
                "서울특별시 성동구 행당동", "서울특별시 성동구 왕십리로 200", "2F",
                new Location(37.561,127.037), space);
    }

    private AdminCafeListQuery query(String q, String region, CafeRegistrationStatus status,
                                    AdminCafeSort sort, int page, int size) {
        return new AdminCafeListQuery(q,region,status,sort,page,size);
    }

    private List<String> ids(AdminCafeListQuery query) {
        return repository.findAll(query).stream().map(AdminCafeListResponse.Item::cafeId).toList();
    }

    @Test
    void summaryExcludesInactiveAndCountsEachStatus() {
        var before = repository.findSummary();
        long a = repository.insertCafe(request("A",null));
        long b = repository.insertCafe(request("B",null));
        long c = repository.insertCafe(request("C",null));
        long d = repository.insertCafe(request("D",null));
        jdbc.update("UPDATE cafes SET registration_status='COMPLETED' WHERE cafe_id=?",a);
        jdbc.update("UPDATE cafes SET registration_status='NEEDS_UPDATE' WHERE cafe_id=?",b);
        assertTrue(repository.lockCafe(d));
        assertEquals(1,repository.softDeleteCafe(d));
        var after = repository.findSummary();
        assertEquals(before.totalCount()+3,after.totalCount());
        assertEquals(before.completedCount()+1,after.completedCount());
        assertEquals(before.pendingCount()+1,after.pendingCount());
        assertEquals(before.needsUpdateCount()+1,after.needsUpdateCount());
    }

    @Test
    void listFiltersAndPagination() {
        long a = repository.insertCafe(request("A",null));
        long b = repository.insertCafe(request("B",null));
        long c = repository.insertCafe(request("C",null));
        repository.lockCafe(c);
        repository.softDeleteCafe(c);
        jdbc.update("UPDATE cafes SET registration_status='COMPLETED' WHERE cafe_id=?",a);
        var q = query(prefix,"성동구",null,AdminCafeSort.CREATED_DESC,0,1);
        assertEquals(2,repository.countAll(q));
        assertEquals(List.of(Long.toString(b)),ids(q));
        assertEquals(List.of(Long.toString(a)),ids(query(prefix,"성동구",null,AdminCafeSort.CREATED_DESC,1,1)));
        assertEquals(List.of(Long.toString(a)),ids(query(prefix,"성동구",CafeRegistrationStatus.COMPLETED,AdminCafeSort.NAME_ASC,0,10)));
        assertEquals(0,repository.countAll(query(prefix,"광진구",null,AdminCafeSort.NAME_ASC,0,10)));
        var item = repository.findAll(q).getFirst();
        assertNull(item.seatCount());
        assertEquals("서울특별시", item.sido());
        assertEquals("성동구", item.sigungu());
        assertEquals(item.sigungu(), item.region());
        assertNull(item.sigunguCode());
    }

    @Test
    void regionFilterUsesTriggerMaintainedColumns() {
        long id = repository.insertCafe(request("region", null));
        jdbc.update("UPDATE cafes SET road_address=? WHERE cafe_id=?", "서울시 광진구 능동로", id);
        assertEquals("광진구", repository.findById(id).orElseThrow().sigungu());
        assertEquals(0, repository.countAll(query(prefix,"성동구",null,AdminCafeSort.NAME_ASC,0,10)));
        assertEquals(List.of(Long.toString(id)), ids(query(prefix,"광진구",null,AdminCafeSort.NAME_ASC,0,10)));
        jdbc.update("UPDATE cafes SET road_address=? WHERE cafe_id=?", "경기도 수원시", id);
        var detail = repository.findById(id).orElseThrow();
        assertNull(detail.region());
        assertNull(detail.sido());
        assertNull(detail.sigungu());
        assertNull(detail.sigunguCode());
        assertEquals(0, repository.countAll(query(prefix,"광진구",null,AdminCafeSort.NAME_ASC,0,10)));
        assertEquals(List.of(Long.toString(id)), ids(query(prefix,"",null,AdminCafeSort.NAME_ASC,0,10)));
    }

    @Test
    void searchTreatsWildcardsLiterally() {
        long a = repository.insertCafe(request("%_!",null));
        repository.insertCafe(request("ordinary",null));
        assertEquals(List.of(Long.toString(a)),ids(query(prefix+"%_!","",null,AdminCafeSort.NAME_ASC,0,10)));
    }

    @Test
    void allSorts() {
        long a = repository.insertCafe(request("A",null));
        long b = repository.insertCafe(request("B",null));
        jdbc.update("UPDATE cafes SET created_at=TIMESTAMPTZ '2020-01-01 00:00:00+00', updated_at=TIMESTAMPTZ '2021-01-01 00:00:00+00' WHERE cafe_id=?",a);
        jdbc.update("UPDATE cafes SET created_at=TIMESTAMPTZ '2021-01-01 00:00:00+00', updated_at=TIMESTAMPTZ '2020-01-01 00:00:00+00' WHERE cafe_id=?",b);
        var asc = List.of(Long.toString(a),Long.toString(b));
        var desc = List.of(Long.toString(b),Long.toString(a));
        assertEquals(asc,ids(query(prefix,"",null,AdminCafeSort.CREATED_ASC,0,10)));
        assertEquals(desc,ids(query(prefix,"",null,AdminCafeSort.CREATED_DESC,0,10)));
        assertEquals(asc,ids(query(prefix,"",null,AdminCafeSort.UPDATED_DESC,0,10)));
        assertEquals(asc,ids(query(prefix,"",null,AdminCafeSort.NAME_ASC,0,10)));
    }

    @Test
    void insertAndDetailMapping() {
        long adminId=admin();
        var req=request("full",space(CafeOutletType.PARTIAL,CafeWifiType.PASSWORD_REQUIRED));
        long id=repository.insertCafe(req);
        repository.insertSpaceInfo(id,req.spaceInfo(),adminId);
        var detail=repository.findById(id).orElseThrow();
        assertEquals(req.name(),detail.name());
        assertEquals("성동구",detail.region());
        assertEquals("서울특별시",detail.sido());
        assertEquals("성동구",detail.sigungu());
        assertNull(detail.sigunguCode());
        assertEquals(37.561,detail.location().lat(),0.000001);
        assertEquals(127.037,detail.location().lng(),0.000001);
        assertEquals(CafeRegistrationStatus.PENDING,detail.registrationStatus());
        assertNotNull(detail.createdAt());
        assertEquals(48,detail.spaceInfo().seatCount());
        assertEquals(16,detail.spaceInfo().seatComposition().singleSeatCount());
        assertEquals(Boolean.TRUE,detail.spaceInfo().outletAvailable());
        assertEquals(Boolean.TRUE,detail.spaceInfo().wifiAvailable());
        assertEquals(req.spaceInfo().visitPurposes(),detail.spaceInfo().visitPurposes());
        assertEquals(adminId,jdbc.queryForObject("SELECT updated_by FROM cafe_space_info WHERE cafe_id=?",Long.class,id));
        assertTrue(detail.images().isEmpty());
    }

    @Test
    void imagesAreOrderedAndSoftDeletePreservesRows() {
        long id=repository.insertCafe(request("images",null));
        repository.insertSpaceInfo(id,space(null,null),admin());
        for (int n : new int[]{2,0,1}) {
            jdbc.update("INSERT INTO cafe_images(cafe_id,image_url,image_type,original_filename,sort_order) VALUES (?,?,?,?,?)",
                    id,"https://example.com/"+n+".jpg",n==0?"MAIN":"ADDITIONAL",n+".jpg",n);
        }
        assertEquals(List.of(0,1,2),repository.findImages(id).stream().map(i->i.sortOrder()).toList());
        assertEquals(3,repository.findById(id).orElseThrow().images().size());
        assertTrue(repository.lockCafe(id));
        assertEquals(1,repository.softDeleteCafe(id));
        assertTrue(repository.findById(id).isEmpty());
        assertTrue(repository.findImages(id).isEmpty());
        assertFalse(repository.lockCafe(id));
        assertEquals(0,repository.softDeleteCafe(id));
        assertEquals(3L,jdbc.queryForObject("SELECT COUNT(*) FROM cafe_images WHERE cafe_id=?",Long.class,id));
        assertEquals(1L,jdbc.queryForObject("SELECT COUNT(*) FROM cafe_space_info WHERE cafe_id=?",Long.class,id));
    }

    @Test
    void missingSpaceAndUnknownCafe() {
        long id=repository.insertCafe(request("empty",null));
        repository.insertSpaceInfo(id,null,1L);
        assertNull(repository.findById(id).orElseThrow().spaceInfo());
        jdbc.update("UPDATE cafes SET location=NULL WHERE cafe_id=?",id);
        assertNull(repository.findById(id).orElseThrow().location());
        assertTrue(repository.findById(-1).isEmpty());
        assertFalse(repository.lockCafe(-1));
    }

    @Test
    void updateAndUpsertPreserveLegacyBooleans() {
        long adminId=admin();
        long id=repository.insertCafe(request("old",null));
        assertTrue(repository.lockCafe(id));
        var before=repository.findById(id).orElseThrow();
        jdbc.update("UPDATE cafes SET updated_at=TIMESTAMPTZ '2020-01-01 00:00:00+00' WHERE cafe_id=?",id);
        assertEquals(1,repository.updateCafe(id,request("new",null)));
        var after=repository.findById(id).orElseThrow();
        assertEquals(prefix+"new",after.name());
        assertEquals(before.createdAt(),after.createdAt());
        assertEquals(before.registrationStatus(),after.registrationStatus());
        assertTrue(after.updatedAt().isAfter(java.time.Instant.parse("2020-01-01T00:00:00Z")));
        repository.upsertSpaceInfo(id,space(null,null),adminId,false,false);
        jdbc.update("UPDATE cafe_space_info SET outlet_available=TRUE,wifi_available=FALSE WHERE cafe_id=?",id);
        repository.upsertSpaceInfo(id,space(null,null),adminId,false,false);
        var preserved=repository.findById(id).orElseThrow().spaceInfo();
        assertEquals(Boolean.TRUE,preserved.outletAvailable());
        assertEquals(Boolean.FALSE,preserved.wifiAvailable());
        repository.upsertSpaceInfo(id,space(null,CafeWifiType.OPEN),adminId,true,true);
        var changed=repository.findById(id).orElseThrow().spaceInfo();
        assertNull(changed.outletAvailable());
        assertEquals(CafeWifiType.OPEN,changed.wifiType());
        assertEquals(Boolean.TRUE,changed.wifiAvailable());
    }

    @Test
    void rollbackRemovesInsertedCafe() {
        long id=repository.insertCafe(request("rollback",null));
        transactionManager.rollback(transaction);
        assertTrue(repository.findById(id).isEmpty());
    }
}
