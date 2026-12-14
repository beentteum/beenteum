package com.beentteum.admin.repository;

import com.beentteum.admin.dto.AdminCafeCreateRequest;
import com.beentteum.admin.dto.AdminCafeCreateRequest.SeatComposition;
import com.beentteum.admin.dto.AdminCafeCreateRequest.SpaceInfo;
import com.beentteum.admin.dto.AdminCafeDetailResponse;
import com.beentteum.admin.dto.AdminCafeListQuery;
import com.beentteum.admin.dto.AdminCafeListResponse;
import com.beentteum.admin.dto.AdminCafeSummaryResponse;
import com.beentteum.admin.model.AdminCafeSort;
import com.beentteum.admin.model.CafeNoiseLevel;
import com.beentteum.admin.model.CafeOutletType;
import com.beentteum.admin.model.CafeRegistrationStatus;
import com.beentteum.admin.model.CafeVisitPurpose;
import com.beentteum.admin.model.CafeWifiType;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 관리자 카페 관리 기능의 데이터 접근을 담당한다.
 */
@Repository
public class AdminCafeRepository {

    private final NamedParameterJdbcTemplate jdbcTemplate;
    private final JsonMapper jsonMapper;

    public AdminCafeRepository(
            NamedParameterJdbcTemplate jdbcTemplate,
            JsonMapper jsonMapper
    ) {
        this.jdbcTemplate = jdbcTemplate;
        this.jsonMapper = jsonMapper;
    }

    // ==================================================
    // 카페 현황 집계
    // ==================================================

    /**
     * 활성 카페의 전체 개수 및 등록 상태별 개수를 조회한다.
     */
    public AdminCafeSummaryResponse findSummary() {

        String sql = """
                SELECT
                    COUNT(*) AS total_count,
                    COUNT(*) FILTER (
                        WHERE registration_status = 'COMPLETED'
                    ) AS completed_count,
                    COUNT(*) FILTER (
                        WHERE registration_status = 'PENDING'
                    ) AS pending_count,
                    COUNT(*) FILTER (
                        WHERE registration_status = 'NEEDS_UPDATE'
                    ) AS needs_update_count
                FROM cafes
                WHERE status = 'ACTIVE'
                """;

        return jdbcTemplate.queryForObject(
                sql,
                Map.of(),
                (rs, rowNum) -> new AdminCafeSummaryResponse(
                        rs.getLong("total_count"),
                        rs.getLong("completed_count"),
                        rs.getLong("pending_count"),
                        rs.getLong("needs_update_count")
                )
        );
    }

    // ==================================================
    // 관리자 카페 목록 조회
    // ==================================================

    /**
     * 검색, 필터, 정렬 및 페이지네이션이 적용된
     * 활성 카페 목록을 조회한다.
     */
    public List<AdminCafeListResponse.Item> findAll(
            AdminCafeListQuery query
    ) {
        ListFilter filter = buildListFilter(query);

        String sql = """
                SELECT
                    c.cafe_id,
                    c.name,
                    c.address,
                    c.road_address,
                    c.sigungu AS region,
                    c.sido,
                    c.sigungu,
                    c.sigungu_code,
                    s.business_hours,
                    s.seat_count,
                    c.registration_status,
                    c.created_at,
                    c.updated_at
                FROM cafes c
                LEFT JOIN cafe_space_info s
                    ON c.cafe_id = s.cafe_id
                """
                + filter.whereClause()
                + buildOrderBy(query.sort())
                + " LIMIT :limit OFFSET :offset";

        filter.parameters()
                .addValue("limit", query.size())
                .addValue(
                        "offset",
                        (long) query.page() * query.size()
                );

        return jdbcTemplate.query(
                sql,
                filter.parameters(),
                (rs, rowNum) -> mapListItem(rs)
        );
    }

    // ==================================================
    // 전체 검색 결과 개수 조회
    // ==================================================

    /**
     * 페이지네이션 적용 전 전체 검색 결과 개수를 조회한다.
     */
    public long countAll(AdminCafeListQuery query) {

        ListFilter filter = buildListFilter(query);

        String sql = """
                SELECT COUNT(*)
                FROM cafes c
                """
                + filter.whereClause();

        Long count = jdbcTemplate.queryForObject(
                sql,
                filter.parameters(),
                Long.class
        );

        return count == null ? 0L : count;
    }

    // ==================================================
    // 관리자 카페 상세 조회
    // ==================================================

    /**
     * 활성 카페의 기본 정보, 공간 정보 및 이미지를 조회한다.
     *
     * 존재하지 않거나 비활성화된 카페는
     * Optional.empty()를 반환한다.
     */
    public Optional<AdminCafeDetailResponse> findById(
            long cafeId
    ) {
        String sql = """
                SELECT
                    c.cafe_id,
                    c.name,
                    c.phone_number,
                    c.address,
                    c.road_address,
                    c.detail_address,
                    c.sigungu AS region,
                    c.sido,
                    c.sigungu,
                    c.sigungu_code,
                    ST_Y(c.location) AS latitude,
                    ST_X(c.location) AS longitude,
                    c.status,
                    c.registration_status,
                    c.created_at,
                    c.updated_at,

                    s.cafe_id AS space_info_cafe_id,
                    s.business_hours,
                    s.seat_type,
                    s.seat_count,
                    s.single_seat_count,
                    s.double_seat_count,
                    s.four_seat_count,
                    s.group_seat_count,
                    s.outlet_type,
                    s.outlet_available,
                    s.wifi_type,
                    s.wifi_available,
                    s.noise_level,
                    s.visit_purposes

                FROM cafes c

                LEFT JOIN cafe_space_info s
                    ON c.cafe_id = s.cafe_id

                WHERE c.cafe_id = :cafeId
                  AND c.status = 'ACTIVE'
                """;

        List<AdminCafeDetailResponse> results =
                jdbcTemplate.query(
                        sql,
                        Map.of("cafeId", cafeId),
                        (rs, rowNum) -> mapDetail(rs)
                );

        if (results.isEmpty()) {
            return Optional.empty();
        }

        AdminCafeDetailResponse detail =
                results.getFirst();

        return Optional.of(
                new AdminCafeDetailResponse(
                        detail.cafeId(),
                        detail.name(),
                        detail.phoneNumber(),
                        detail.address(),
                        detail.roadAddress(),
                        detail.detailAddress(),
                        detail.region(),
                        detail.sido(),
                        detail.sigungu(),
                        detail.sigunguCode(),
                        detail.location(),
                        detail.status(),
                        detail.registrationStatus(),
                        detail.spaceInfo(),
                        findImages(cafeId),
                        detail.createdAt(),
                        detail.updatedAt()
                )
        );
    }

    // ==================================================
    // 카페 이미지 조회
    // ==================================================

    /**
     * 활성 카페의 대표 이미지 및 추가 이미지를
     * 표시 순서대로 조회한다.
     *
     * 이미지가 없는 경우 빈 리스트를 반환한다.
     */
    public List<AdminCafeDetailResponse.Image> findImages(
            long cafeId
    ) {
        String sql = """
                SELECT
                    i.image_id,
                    i.image_url,
                    i.image_type,
                    i.original_filename,
                    i.sort_order
                FROM cafe_images i
                JOIN cafes c
                    ON i.cafe_id = c.cafe_id
                WHERE i.cafe_id = :cafeId
                  AND c.status = 'ACTIVE'
                ORDER BY i.sort_order ASC,
                         i.image_id ASC
                """;

        return jdbcTemplate.query(
                sql,
                Map.of("cafeId", cafeId),
                (rs, rowNum) ->
                        new AdminCafeDetailResponse.Image(
                                Long.toString(
                                        rs.getLong("image_id")
                                ),
                                rs.getString("image_url"),
                                rs.getString("image_type"),
                                rs.getString("original_filename"),
                                rs.getObject(
                                        "sort_order",
                                        Integer.class
                                )
                        )
        );
    }

    // ==================================================
    // 카페 기본 정보 등록
    // ==================================================

    /**
     * 신규 카페를 등록하고 생성된 카페 ID를 반환한다.
     * 요청 검증 및 트랜잭션 관리는 Service에서 담당한다.
     */
    public long insertCafe(AdminCafeCreateRequest request) {
        String sql = """
                INSERT INTO cafes (
                    name,
                    phone_number,
                    address,
                    road_address,
                    detail_address,
                    location,
                    status,
                    registration_status,
                    created_at,
                    updated_at
                )
                VALUES (
                    :name,
                    :phoneNumber,
                    :address,
                    :roadAddress,
                    :detailAddress,
                    ST_SetSRID(
                        ST_MakePoint(:longitude, :latitude),
                        4326
                    ),
                    'ACTIVE',
                    'PENDING',
                    CURRENT_TIMESTAMP,
                    CURRENT_TIMESTAMP
                )
                RETURNING cafe_id
                """;

        MapSqlParameterSource parameters =
                new MapSqlParameterSource()
                        .addValue("name", request.name())
                        .addValue("phoneNumber", request.phoneNumber())
                        .addValue("address", request.address())
                        .addValue("roadAddress", request.roadAddress())
                        .addValue("detailAddress", request.detailAddress())
                        .addValue("latitude", request.location().lat())
                        .addValue("longitude", request.location().lng());

        Long cafeId = jdbcTemplate.queryForObject(
                sql,
                parameters,
                Long.class
        );

        if (cafeId == null) {
            throw new IllegalStateException(
                    "등록된 카페 ID를 확인할 수 없습니다."
            );
        }

        return cafeId;
    }

    // ==================================================
    // 카페 공간 정보 등록
    // ==================================================

    /**
     * 신규 카페의 공간 정보를 등록한다.
     * 공간 정보가 입력되지 않은 경우 행을 생성하지 않는다.
     */
    public void insertSpaceInfo(
            long cafeId,
            SpaceInfo spaceInfo,
            long adminId
    ) {
        if (spaceInfo == null) {
            return;
        }

        String sql = """
                INSERT INTO cafe_space_info (
                    cafe_id,
                    business_hours,
                    seat_type,
                    seat_count,
                    single_seat_count,
                    double_seat_count,
                    four_seat_count,
                    group_seat_count,
                    outlet_type,
                    outlet_available,
                    wifi_type,
                    wifi_available,
                    noise_level,
                    visit_purposes,
                    updated_by,
                    updated_at
                )
                VALUES (
                    :cafeId,
                    CAST(:businessHours AS JSONB),
                    :seatType,
                    :seatCount,
                    :singleSeatCount,
                    :doubleSeatCount,
                    :fourSeatCount,
                    :groupSeatCount,
                    :outletType,
                    :outletAvailable,
                    :wifiType,
                    :wifiAvailable,
                    :noiseLevel,
                    CAST(:visitPurposes AS JSONB),
                    :adminId,
                    CURRENT_TIMESTAMP
                )
                """;

        MapSqlParameterSource parameters =
                buildSpaceInfoParameters(cafeId, spaceInfo, adminId);

        jdbcTemplate.update(sql, parameters);
    }

    // ==================================================
    // 카페 기본 정보 수정
    // ==================================================

    /**
     * 검증 및 PATCH 병합이 완료된 기본 정보를 저장한다.
     * 호출자는 같은 트랜잭션에서 카페 행을 먼저 잠가야 한다.
     * 등록 상태, 외부 장소 ID 및 등록일은 변경하지 않는다.
     */
    public int updateCafe(long cafeId, AdminCafeCreateRequest request) {
        String sql = """
                UPDATE cafes
                SET name = :name,
                    phone_number = :phoneNumber,
                    address = :address,
                    road_address = :roadAddress,
                    detail_address = :detailAddress,
                    location = ST_SetSRID(
                        ST_MakePoint(:longitude, :latitude), 4326
                    ),
                    updated_at = CURRENT_TIMESTAMP
                WHERE cafe_id = :cafeId
                  AND status = 'ACTIVE'
                """;

        MapSqlParameterSource parameters = new MapSqlParameterSource()
                .addValue("cafeId", cafeId)
                .addValue("name", request.name())
                .addValue("phoneNumber", request.phoneNumber())
                .addValue("address", request.address())
                .addValue("roadAddress", request.roadAddress())
                .addValue("detailAddress", request.detailAddress())
                .addValue("longitude", request.location().lng())
                .addValue("latitude", request.location().lat());

        return jdbcTemplate.update(sql, parameters);
    }

    // ==================================================
    // 카페 공간 정보 등록 및 수정
    // ==================================================

    /**
     * 병합된 공간 정보를 저장한다. 기존 행이 없으면 생성한다.
     * 공간 정보가 요청에서 생략되면 Service는 이 메서드를 호출하지 않는다.
     * outletSpecified / wifiSpecified는 원본 PATCH의 필드 존재 여부다.
     * 명시적 null은 상세 유형과 Boolean을 모두 초기화한다.
     * 호출자는 같은 트랜잭션에서 활성 카페 행을 먼저 잠가야 한다.
     */
    public void upsertSpaceInfo(
            long cafeId,
            SpaceInfo spaceInfo,
            long adminId,
            boolean outletSpecified,
            boolean wifiSpecified
    ) {
        if (spaceInfo == null) {
            return;
        }

        String sql = """
                INSERT INTO cafe_space_info (
                    cafe_id,
                    business_hours,
                    seat_type,
                    seat_count,
                    single_seat_count,
                    double_seat_count,
                    four_seat_count,
                    group_seat_count,
                    outlet_type,
                    outlet_available,
                    wifi_type,
                    wifi_available,
                    noise_level,
                    visit_purposes,
                    updated_by,
                    updated_at
                )
                VALUES (
                    :cafeId,
                    CAST(:businessHours AS JSONB),
                    :seatType,
                    :seatCount,
                    :singleSeatCount,
                    :doubleSeatCount,
                    :fourSeatCount,
                    :groupSeatCount,
                    :outletType,
                    :outletAvailable,
                    :wifiType,
                    :wifiAvailable,
                    :noiseLevel,
                    CAST(:visitPurposes AS JSONB),
                    :adminId,
                    CURRENT_TIMESTAMP
                )
                ON CONFLICT (cafe_id) DO UPDATE SET
                    business_hours = EXCLUDED.business_hours,
                    seat_type = EXCLUDED.seat_type,
                    seat_count = EXCLUDED.seat_count,
                    single_seat_count = EXCLUDED.single_seat_count,
                    double_seat_count = EXCLUDED.double_seat_count,
                    four_seat_count = EXCLUDED.four_seat_count,
                    group_seat_count = EXCLUDED.group_seat_count,
                    outlet_type = CASE WHEN :outletSpecified
                        THEN EXCLUDED.outlet_type ELSE cafe_space_info.outlet_type END,
                    outlet_available = CASE WHEN :outletSpecified
                        THEN EXCLUDED.outlet_available ELSE cafe_space_info.outlet_available END,
                    wifi_type = CASE WHEN :wifiSpecified
                        THEN EXCLUDED.wifi_type ELSE cafe_space_info.wifi_type END,
                    wifi_available = CASE WHEN :wifiSpecified
                        THEN EXCLUDED.wifi_available ELSE cafe_space_info.wifi_available END,
                    noise_level = EXCLUDED.noise_level,
                    visit_purposes = EXCLUDED.visit_purposes,
                    updated_by = EXCLUDED.updated_by,
                    updated_at = CURRENT_TIMESTAMP
                """;

        MapSqlParameterSource parameters =
                buildSpaceInfoParameters(cafeId, spaceInfo, adminId)
                        .addValue("outletSpecified", outletSpecified)
                        .addValue("wifiSpecified", wifiSpecified);

        jdbcTemplate.update(sql, parameters);
    }

    // ==================================================
    // 카페 행 잠금 및 논리 삭제
    // ==================================================

    /**
     * 활성 카페 행을 FOR UPDATE로 잠근다.
     * 호출자는 쓰기 트랜잭션 안에서 관리자 권한 검증 및 필요한
     * 회원 행 잠금 이후, 카페 조회/병합/수정 전에 호출해야 한다.
     * 잠금은 트랜잭션 종료 시 해제된다.
     */
    public boolean lockCafe(long cafeId) {
        String sql = """
                SELECT cafe_id
                FROM cafes
                WHERE cafe_id = :cafeId
                  AND status = 'ACTIVE'
                FOR UPDATE
                """;

        return !jdbcTemplate.query(
                sql,
                Map.of("cafeId", cafeId),
                (rs, rowNum) -> rs.getLong("cafe_id")
        ).isEmpty();
    }

    /**
     * 활성 카페를 논리 삭제한다. 연관 데이터는 삭제하지 않는다.
     * 호출자는 동일 트랜잭션에서 lockCafe() 성공 후 호출한다.
     * 반환값은 변경된 행 수이며 0이면 대상이 없거나 이미 비활성이다.
     */
    public int softDeleteCafe(long cafeId) {
        String sql = """
                UPDATE cafes
                SET status = 'INACTIVE',
                    updated_at = CURRENT_TIMESTAMP
                WHERE cafe_id = :cafeId
                  AND status = 'ACTIVE'
                """;

        return jdbcTemplate.update(sql, Map.of("cafeId", cafeId));
    }

    // ==================================================
    // 공간 정보 SQL 파라미터 생성
    // ==================================================

    /**
     * 신규 공간 정보의 상세 유형과 Boolean 값을 일치시킨다.
     */
    private MapSqlParameterSource buildSpaceInfoParameters(
            long cafeId,
            SpaceInfo spaceInfo,
            long adminId
    ) {
        SeatComposition seats = spaceInfo.seatComposition();
        CafeOutletType outletType = spaceInfo.outletType();
        CafeWifiType wifiType = spaceInfo.wifiType();

        Boolean outletAvailable = outletType == null
                ? null
                : outletType.isAvailable();

        Boolean wifiAvailable = wifiType == null
                ? null
                : wifiType.isAvailable();

        return new MapSqlParameterSource()
                .addValue("cafeId", cafeId)
                .addValue("businessHours", writeJson(spaceInfo.businessHours()))
                .addValue("seatType", spaceInfo.seatType())
                .addValue("seatCount", spaceInfo.seatCount())
                .addValue("singleSeatCount", seats == null ? null : seats.singleSeatCount())
                .addValue("doubleSeatCount", seats == null ? null : seats.doubleSeatCount())
                .addValue("fourSeatCount", seats == null ? null : seats.fourSeatCount())
                .addValue("groupSeatCount", seats == null ? null : seats.groupSeatCount())
                .addValue("outletType", enumName(outletType))
                .addValue("outletAvailable", outletAvailable)
                .addValue("wifiType", enumName(wifiType))
                .addValue("wifiAvailable", wifiAvailable)
                .addValue("noiseLevel", enumName(spaceInfo.noiseLevel()))
                .addValue("visitPurposes", writeJson(spaceInfo.visitPurposes()))
                .addValue("adminId", adminId);
    }

    // ==================================================
    // 공통 검색 및 필터 조건
    // ==================================================

    /**
     * 목록 조회와 전체 결과 개수 조회에서
     * 공통으로 사용하는 검색 조건을 생성한다.
     */
    private ListFilter buildListFilter(
            AdminCafeListQuery query
    ) {
        StringBuilder where = new StringBuilder(
                " WHERE c.status = 'ACTIVE'"
        );

        MapSqlParameterSource parameters =
                new MapSqlParameterSource();

        // 카페명, 지번 주소, 도로명 주소 검색
        if (!query.q().isBlank()) {
            where.append("""

                    AND (
                        c.name ILIKE :keyword ESCAPE '!'
                        OR c.address ILIKE :keyword ESCAPE '!'
                        OR c.road_address ILIKE :keyword ESCAPE '!'
                    )
                    """);

            parameters.addValue(
                    "keyword",
                    "%" + escapeLike(query.q()) + "%"
            );
        }

        // 자치구 단위 지역 필터
        if (!query.region().isBlank()) {
            where.append(" AND c.sido = '서울특별시' AND c.sigungu = :region");

            parameters.addValue(
                    "region",
                    query.region()
            );
        }

        // 정보 등록 상태 필터
        if (query.registrationStatus() != null) {
            where.append(
                    " AND c.registration_status = :registrationStatus"
            );

            parameters.addValue(
                    "registrationStatus",
                    query.registrationStatus().name()
            );
        }

        return new ListFilter(
                where.toString(),
                parameters
        );
    }

    // ==================================================
    // 정렬 조건
    // ==================================================

    /**
     * Enum으로 제한된 정렬 조건만 사용한다.
     */
    private String buildOrderBy(AdminCafeSort sort) {

        return switch (sort) {

            case CREATED_DESC ->
                    " ORDER BY c.created_at DESC NULLS LAST, c.cafe_id DESC";

            case CREATED_ASC ->
                    " ORDER BY c.created_at ASC NULLS LAST, c.cafe_id ASC";

            case UPDATED_DESC ->
                    " ORDER BY c.updated_at DESC NULLS LAST, c.cafe_id DESC";

            case NAME_ASC ->
                    " ORDER BY c.name ASC, c.cafe_id ASC";
        };
    }

    // ==================================================
    // 검색어 특수문자 처리
    // ==================================================

    /**
     * LIKE 검색의 와일드카드 문자를 일반 문자로 처리한다.
     */
    private String escapeLike(String value) {

        return value
                .replace("!", "!!")
                .replace("%", "!%")
                .replace("_", "!_");
    }

    // ==================================================
    // 목록 조회 결과 매핑
    // ==================================================

    private AdminCafeListResponse.Item mapListItem(
            ResultSet rs
    ) throws SQLException {

        return new AdminCafeListResponse.Item(
                Long.toString(rs.getLong("cafe_id")),
                rs.getString("name"),
                rs.getString("address"),
                rs.getString("road_address"),
                rs.getString("region"),
                rs.getString("sido"),
                rs.getString("sigungu"),
                rs.getString("sigungu_code"),
                readJson(rs, "business_hours"),
                rs.getObject("seat_count", Integer.class),
                CafeRegistrationStatus.valueOf(
                        rs.getString("registration_status")
                ),
                readInstant(rs, "created_at"),
                readInstant(rs, "updated_at")
        );
    }

    // ==================================================
    // 상세 조회 결과 매핑
    // ==================================================

    private AdminCafeDetailResponse mapDetail(
            ResultSet rs
    ) throws SQLException {

        return new AdminCafeDetailResponse(
                Long.toString(rs.getLong("cafe_id")),
                rs.getString("name"),
                rs.getString("phone_number"),
                rs.getString("address"),
                rs.getString("road_address"),
                rs.getString("detail_address"),
                rs.getString("region"),
                rs.getString("sido"),
                rs.getString("sigungu"),
                rs.getString("sigungu_code"),
                mapLocation(rs),
                rs.getString("status"),
                CafeRegistrationStatus.valueOf(
                        rs.getString("registration_status")
                ),
                mapSpaceInfo(rs),
                List.of(),
                readInstant(rs, "created_at"),
                readInstant(rs, "updated_at")
        );
    }

    // ==================================================
    // 위치 정보 매핑
    // ==================================================

    /**
     * PostGIS 좌표를 위도와 경도로 변환한다.
     *
     * 기존 카페에 위치 정보가 없는 경우 null을 반환한다.
     */
    private AdminCafeDetailResponse.Location mapLocation(
            ResultSet rs
    ) throws SQLException {

        Double latitude =
                rs.getObject("latitude", Double.class);

        Double longitude =
                rs.getObject("longitude", Double.class);

        if (latitude == null || longitude == null) {
            return null;
        }

        return new AdminCafeDetailResponse.Location(
                latitude,
                longitude
        );
    }

    // ==================================================
    // 공간 정보 매핑
    // ==================================================

    /**
     * 공간 정보가 등록되지 않은 카페는 null을 반환한다.
     *
     * 기존 Boolean 정보와 신규 상세 유형을
     * 각각 매핑하여 데이터 손실을 방지한다.
     */
    private AdminCafeDetailResponse.SpaceInfo mapSpaceInfo(
            ResultSet rs
    ) throws SQLException {

        if (rs.getObject("space_info_cafe_id") == null) {
            return null;
        }

        return new AdminCafeDetailResponse.SpaceInfo(
                readJson(rs, "business_hours"),
                rs.getString("seat_type"),
                rs.getObject("seat_count", Integer.class),
                mapSeatComposition(rs),
                readEnum(
                        rs,
                        "outlet_type",
                        CafeOutletType.class
                ),
                rs.getObject(
                        "outlet_available",
                        Boolean.class
                ),
                readEnum(
                        rs,
                        "wifi_type",
                        CafeWifiType.class
                ),
                rs.getObject(
                        "wifi_available",
                        Boolean.class
                ),
                readEnum(
                        rs,
                        "noise_level",
                        CafeNoiseLevel.class
                ),
                readVisitPurposes(rs)
        );
    }

    // ==================================================
    // 좌석 구성 매핑
    // ==================================================

    /**
     * 좌석 유형별 실제 좌석 수를 매핑한다.
     *
     * 모든 좌석 구성 정보가 미등록이면 null을 반환한다.
     */
    private AdminCafeDetailResponse.SeatComposition
            mapSeatComposition(
                    ResultSet rs
            ) throws SQLException {

        Integer single = rs.getObject(
                "single_seat_count", Integer.class
        );

        Integer doubleSeat = rs.getObject(
                "double_seat_count", Integer.class
        );

        Integer four = rs.getObject(
                "four_seat_count", Integer.class
        );

        Integer group = rs.getObject(
                "group_seat_count", Integer.class
        );

        if (single == null
                && doubleSeat == null
                && four == null
                && group == null) {
            return null;
        }

        return new AdminCafeDetailResponse.SeatComposition(
                single,
                doubleSeat,
                four,
                group
        );
    }

    // ==================================================
    // 방문 목적 매핑
    // ==================================================

    /**
     * JSONB 배열을 방문 목적 Enum 리스트로 변환한다.
     *
     * 미등록(null)과 빈 배열([])을 구분한다.
     */
    private List<CafeVisitPurpose> readVisitPurposes(
            ResultSet rs
    ) throws SQLException {

        JsonNode node = readJson(rs, "visit_purposes");

        if (node == null || node.isNull()) {
            return null;
        }

        List<CafeVisitPurpose> purposes =
                new ArrayList<>();

        for (JsonNode value : node) {
            purposes.add(
                    CafeVisitPurpose.valueOf(
                            value.stringValue()
                    )
            );
        }

        return purposes;
    }

    // ==================================================
    // Enum 공통 매핑
    // ==================================================

    /**
     * DB 문자열을 지정된 Enum으로 변환한다.
     */
    private <E extends Enum<E>> E readEnum(
            ResultSet rs,
            String column,
            Class<E> enumType
    ) throws SQLException {

        String value = rs.getString(column);

        return value == null
                ? null
                : Enum.valueOf(enumType, value);
    }

    // ==================================================
    // 공통 자료형 매핑
    // ==================================================

    /**
     * PostgreSQL JSONB 데이터를 JsonNode로 변환한다.
     */
    private JsonNode readJson(
            ResultSet rs,
            String column
    ) throws SQLException {

        String json = rs.getString(column);

        return json == null
                ? null
                : jsonMapper.readTree(json);
    }

    /**
     * Java 객체를 PostgreSQL JSONB 저장용 문자열로 변환한다.
     * Java null은 JSON 문자열 "null"이 아닌 SQL NULL로 전달한다.
     */
    private String writeJson(Object value) {
        return value == null
                ? null
                : jsonMapper.writeValueAsString(value);
    }

    /**
     * Enum을 DB 저장용 문자열로 변환한다.
     */
    private String enumName(Enum<?> value) {
        return value == null
                ? null
                : value.name();
    }

    /**
     * PostgreSQL TIMESTAMPTZ를 Instant로 변환한다.
     */
    private Instant readInstant(
            ResultSet rs,
            String column
    ) throws SQLException {

        OffsetDateTime value =
                rs.getObject(
                        column,
                        OffsetDateTime.class
                );

        return value == null
                ? null
                : value.toInstant();
    }

    // ==================================================
    // 공통 검색 조건 내부 모델
    // ==================================================

    private record ListFilter(
            String whereClause,
            MapSqlParameterSource parameters
    ) {
    }
}
