-- BEENTEUM 관리자 카페 및 공간 정보 관리 확장
-- Flyway Migration: V4__extend_admin_cafe_management.sql
-- PostgreSQL / PostGIS
--
-- 기존 V1, V2, V3 스키마 및 데이터 유지
-- 관리자 카페 CRUD 기능 지원

-- ==================================================
-- 1. 카페 기본 정보 확장
-- ==================================================

ALTER TABLE cafes
    ADD COLUMN phone_number VARCHAR(30),
    ADD COLUMN detail_address TEXT,
    ADD COLUMN registration_status VARCHAR(20)
        NOT NULL DEFAULT 'NEEDS_UPDATE',
    ADD COLUMN created_at TIMESTAMPTZ,
    ADD COLUMN updated_at TIMESTAMPTZ;

ALTER TABLE cafes
    ADD CONSTRAINT chk_cafes_registration_status
        CHECK (
            registration_status IN (
                'COMPLETED',
                'PENDING',
                'NEEDS_UPDATE'
            )
        );

-- 기존 카페는 정보 보완 필요 상태로 유지하고,
-- 신규 등록 카페는 검토 중 상태를 기본값으로 사용한다.

ALTER TABLE cafes
    ALTER COLUMN registration_status SET DEFAULT 'PENDING',
    ALTER COLUMN created_at SET DEFAULT CURRENT_TIMESTAMP,
    ALTER COLUMN updated_at SET DEFAULT CURRENT_TIMESTAMP;

-- ==================================================
-- 2. 카페 공간 정보 확장
-- ==================================================

ALTER TABLE cafe_space_info
    ADD COLUMN single_seat_count INTEGER,
    ADD COLUMN double_seat_count INTEGER,
    ADD COLUMN four_seat_count INTEGER,
    ADD COLUMN group_seat_count INTEGER,
    ADD COLUMN outlet_type VARCHAR(20),
    ADD COLUMN wifi_type VARCHAR(20),
    ADD COLUMN visit_purposes JSONB;

-- ==================================================
-- 3. 좌석 구성 제약조건
-- ==================================================

ALTER TABLE cafe_space_info
    ADD CONSTRAINT chk_cafe_single_seat_count
        CHECK (
            single_seat_count IS NULL
            OR single_seat_count >= 0
        ),

    ADD CONSTRAINT chk_cafe_double_seat_count
        CHECK (
            double_seat_count IS NULL
            OR double_seat_count >= 0
        ),

    ADD CONSTRAINT chk_cafe_four_seat_count
        CHECK (
            four_seat_count IS NULL
            OR four_seat_count >= 0
        ),

    ADD CONSTRAINT chk_cafe_group_seat_count
        CHECK (
            group_seat_count IS NULL
            OR group_seat_count >= 0
        );

-- 좌석 구성 합계는 INTEGER 허용 범위를 초과할 수 없다.
-- BIGINT 변환을 통해 합계 계산 시 오버플로를 방지한다.

ALTER TABLE cafe_space_info
    ADD CONSTRAINT chk_cafe_seat_composition_range
        CHECK (
            COALESCE(single_seat_count, 0)::BIGINT
            + COALESCE(double_seat_count, 0)::BIGINT
            + COALESCE(four_seat_count, 0)::BIGINT
            + COALESCE(group_seat_count, 0)::BIGINT
            <= 2147483647
        );

-- 일부 좌석 유형만 입력한 경우에도
-- 구성 합계가 전체 좌석 수를 초과할 수 없다.

ALTER TABLE cafe_space_info
    ADD CONSTRAINT chk_cafe_seat_composition_limit
        CHECK (
            seat_count IS NULL
            OR (
                COALESCE(single_seat_count, 0)::BIGINT
                + COALESCE(double_seat_count, 0)::BIGINT
                + COALESCE(four_seat_count, 0)::BIGINT
                + COALESCE(group_seat_count, 0)::BIGINT
                <= seat_count
            )
        );

-- 전체 좌석 수와 모든 좌석 유형이 입력된 경우
-- 구성 합계와 전체 좌석 수가 일치해야 한다.

ALTER TABLE cafe_space_info
    ADD CONSTRAINT chk_cafe_seat_composition_total
        CHECK (
            seat_count IS NULL
            OR single_seat_count IS NULL
            OR double_seat_count IS NULL
            OR four_seat_count IS NULL
            OR group_seat_count IS NULL
            OR (
                single_seat_count::BIGINT
                + double_seat_count::BIGINT
                + four_seat_count::BIGINT
                + group_seat_count::BIGINT
                = seat_count
            )
        );

-- ==================================================
-- 4. 편의시설 상세 유형 제약조건
-- ==================================================

ALTER TABLE cafe_space_info
    ADD CONSTRAINT chk_cafe_outlet_type
        CHECK (
            outlet_type IS NULL
            OR outlet_type IN (
                'ALL',
                'PARTIAL',
                'NONE'
            )
        ),

    ADD CONSTRAINT chk_cafe_wifi_type
        CHECK (
            wifi_type IS NULL
            OR wifi_type IN (
                'OPEN',
                'PASSWORD_REQUIRED',
                'NONE'
            )
        );

-- 상세 유형이 존재하면 기존 Boolean 값과 일치해야 한다.
-- 상세 유형이 없는 기존 데이터의 Boolean 값은 보존한다.

ALTER TABLE cafe_space_info
    ADD CONSTRAINT chk_cafe_outlet_consistency
        CHECK (
            outlet_type IS NULL
            OR outlet_available IS NOT DISTINCT FROM
                (outlet_type IN ('ALL', 'PARTIAL'))
        ),

    ADD CONSTRAINT chk_cafe_wifi_consistency
        CHECK (
            wifi_type IS NULL
            OR wifi_available IS NOT DISTINCT FROM
                (wifi_type IN ('OPEN', 'PASSWORD_REQUIRED'))
        );

-- ==================================================
-- 5. 방문 목적 제약조건
-- ==================================================

ALTER TABLE cafe_space_info
    ADD CONSTRAINT chk_cafe_visit_purposes
        CHECK (
            visit_purposes IS NULL
            OR (
                jsonb_typeof(visit_purposes) = 'array'
                AND visit_purposes <@
                    '["STUDY", "WORK", "CONVERSATION", "REST"]'::JSONB
            )
        );

-- 목적별 검색 필터 지원

CREATE INDEX idx_cafe_space_info_visit_purposes
    ON cafe_space_info USING GIN (visit_purposes);

-- ==================================================
-- 6. 카페 이미지 테이블
-- ==================================================

CREATE TABLE cafe_images (

    image_id BIGINT
        GENERATED BY DEFAULT AS IDENTITY
        PRIMARY KEY,

    cafe_id BIGINT NOT NULL
        REFERENCES cafes(cafe_id),

    image_url TEXT NOT NULL,

    image_type VARCHAR(20) NOT NULL,

    original_filename TEXT NOT NULL,

    sort_order INTEGER NOT NULL,

    created_at TIMESTAMPTZ NOT NULL
        DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT chk_cafe_images_type
        CHECK (
            image_type IN (
                'MAIN',
                'ADDITIONAL'
            )
        ),

    CONSTRAINT chk_cafe_images_url
        CHECK (
            BTRIM(image_url) <> ''
        ),

    CONSTRAINT chk_cafe_images_filename
        CHECK (
            BTRIM(original_filename) <> ''
        ),

    CONSTRAINT chk_cafe_images_sort_order
        CHECK (
            (
                image_type = 'MAIN'
                AND sort_order = 0
            )
            OR (
                image_type = 'ADDITIONAL'
                AND sort_order BETWEEN 1 AND 4
            )
        ),

    CONSTRAINT uq_cafe_images_sort_order
        UNIQUE (cafe_id, sort_order)
);

-- 카페별 대표 이미지는 최대 한 개만 허용한다.

CREATE UNIQUE INDEX uq_cafe_images_main
    ON cafe_images (cafe_id)
    WHERE image_type = 'MAIN';

-- ==================================================
-- 7. 관리자 카페 목록 조회 인덱스
-- ==================================================

CREATE INDEX idx_cafes_admin_registration_status
    ON cafes (registration_status)
    WHERE status = 'ACTIVE';

CREATE INDEX idx_cafes_admin_created_at
    ON cafes (
        created_at DESC NULLS LAST,
        cafe_id DESC
    )
    WHERE status = 'ACTIVE';

CREATE INDEX idx_cafes_admin_updated_at
    ON cafes (
        updated_at DESC NULLS LAST,
        cafe_id DESC
    )
    WHERE status = 'ACTIVE';

-- ==================================================
-- 8. 공통 지역 정보 관리 (서울 25개 자치구)
-- ==================================================
-- 주소 원문, 좌표, admin_dong_code 및 commercial_area_code는 유지한다.
-- 서울 외 지역 및 자치구 확인 실패 시 신규 지역 필드만 NULL 처리한다.
-- 정확한 행정구역 코드 확보 전까지 sigungu_code는 NULL이다.

ALTER TABLE cafes
    ADD COLUMN sido VARCHAR(30),
    ADD COLUMN sigungu VARCHAR(50),
    ADD COLUMN sigungu_code VARCHAR(10),
    ADD CONSTRAINT chk_cafes_sigungu_sido
        CHECK (sigungu IS NULL OR sido IS NOT NULL),
    ADD CONSTRAINT chk_cafes_sigungu_code_region
        CHECK (sigungu_code IS NULL OR sigungu IS NOT NULL);

-- 함수는 Flyway가 선택한 현재 스키마에 생성한다.
-- 함수 내부의 다른 함수 참조는 생성 시점의 search_path로 고정한다.
CREATE FUNCTION beenteum_address_sido(raw_address TEXT)
RETURNS TEXT
LANGUAGE SQL IMMUTABLE STRICT
AS $region$
    SELECT CASE SUBSTRING(raw_address FROM '^[[:space:]]*([^[:space:]]+)')
        WHEN '서울특별시' THEN '서울특별시'
        WHEN '서울시' THEN '서울특별시'
        WHEN '서울' THEN '서울특별시'
        WHEN '부산광역시' THEN '부산광역시'
        WHEN '부산시' THEN '부산광역시'
        WHEN '부산' THEN '부산광역시'
        WHEN '대구광역시' THEN '대구광역시'
        WHEN '대구시' THEN '대구광역시'
        WHEN '대구' THEN '대구광역시'
        WHEN '인천광역시' THEN '인천광역시'
        WHEN '인천시' THEN '인천광역시'
        WHEN '인천' THEN '인천광역시'
        WHEN '광주광역시' THEN '광주광역시'
        WHEN '대전광역시' THEN '대전광역시'
        WHEN '대전시' THEN '대전광역시'
        WHEN '대전' THEN '대전광역시'
        WHEN '울산광역시' THEN '울산광역시'
        WHEN '울산시' THEN '울산광역시'
        WHEN '울산' THEN '울산광역시'
        WHEN '세종특별자치시' THEN '세종특별자치시'
        WHEN '세종시' THEN '세종특별자치시'
        WHEN '세종' THEN '세종특별자치시'
        WHEN '경기도' THEN '경기도'
        WHEN '경기' THEN '경기도'
        WHEN '강원특별자치도' THEN '강원특별자치도'
        WHEN '강원도' THEN '강원특별자치도'
        WHEN '강원' THEN '강원특별자치도'
        WHEN '충청북도' THEN '충청북도'
        WHEN '충북' THEN '충청북도'
        WHEN '충청남도' THEN '충청남도'
        WHEN '충남' THEN '충청남도'
        WHEN '전북특별자치도' THEN '전북특별자치도'
        WHEN '전라북도' THEN '전북특별자치도'
        WHEN '전북' THEN '전북특별자치도'
        WHEN '전라남도' THEN '전라남도'
        WHEN '전남' THEN '전라남도'
        WHEN '경상북도' THEN '경상북도'
        WHEN '경북' THEN '경상북도'
        WHEN '경상남도' THEN '경상남도'
        WHEN '경남' THEN '경상남도'
        WHEN '제주특별자치도' THEN '제주특별자치도'
        WHEN '제주도' THEN '제주특별자치도'
        WHEN '제주' THEN '제주특별자치도'
        ELSE NULL
    END;
$region$;

CREATE FUNCTION beenteum_seoul_sigungu(raw_address TEXT)
RETURNS TEXT
LANGUAGE SQL IMMUTABLE STRICT
AS $region$
    SELECT CASE WHEN district IN (
            '강남구', '강동구', '강북구', '강서구', '관악구',
            '광진구', '구로구', '금천구', '노원구', '도봉구',
            '동대문구', '동작구', '마포구', '서대문구', '서초구',
            '성동구', '성북구', '송파구', '양천구', '영등포구',
            '용산구', '은평구', '종로구', '중구', '중랑구'
        ) THEN district ELSE NULL END
    FROM (
        SELECT SUBSTRING(raw_address FROM '^[[:space:]]*(?:서울특별시|서울시|서울)[[:space:]]+([^[:space:]]+)(?:[[:space:]]|$)') AS district
    ) AS parsed;
$region$;

-- 도로명 주소 우선. 확인되지 않으면 지번 주소로 보완한다.
-- 도로명 주소가 명확히 서울 외 지역이면 서울 지번으로 덮어쓰지 않는다.
-- 도로명/지번에서 모두 정상 서울 자치구가 확인되면 도로명 우선이다.
-- 자치구까지 확인된 경우에만 시·도와 자치구를 함께 저장한다.
CREATE FUNCTION beenteum_derive_cafe_region(road TEXT, lot TEXT)
RETURNS TABLE (sido TEXT, sigungu TEXT)
LANGUAGE SQL IMMUTABLE
SET search_path FROM CURRENT
AS $region$
    WITH candidates AS (
        SELECT beenteum_address_sido(road) AS road_sido,
               beenteum_seoul_sigungu(road) AS road_district,
               beenteum_seoul_sigungu(lot) AS lot_district
    ), resolved AS (
        SELECT CASE
            WHEN road_sido IS NOT NULL AND road_sido <> '서울특별시' THEN NULL
            ELSE COALESCE(road_district, lot_district)
        END AS district
        FROM candidates
    )
    SELECT CASE WHEN district IS NOT NULL THEN '서울특별시'::TEXT END,
           district
    FROM resolved;
$region$;

-- 기존 카페 Backfill: ACTIVE/INACTIVE 모두 처리.
-- 기존 주소, 위치, 상태, 등록 상태 및 수정 시각은 직접 변경하지 않는다.
WITH derived AS (
    SELECT c.cafe_id, r.sido, r.sigungu
    FROM cafes c
    CROSS JOIN LATERAL beenteum_derive_cafe_region(c.road_address, c.address) AS r
)
UPDATE cafes c
SET sido = d.sido,
    sigungu = d.sigungu,
    sigungu_code = NULL
FROM derived d
WHERE c.cafe_id = d.cafe_id
  AND (c.sido IS DISTINCT FROM d.sido
       OR c.sigungu IS DISTINCT FROM d.sigungu
       OR c.sigungu_code IS NOT NULL);

-- 모든 INSERT 및 주소 변경 경로에서 동일한 지역 파생 규칙 적용.
CREATE FUNCTION beenteum_sync_cafe_region()
RETURNS TRIGGER
LANGUAGE plpgsql
SET search_path FROM CURRENT
AS $region$
BEGIN
    IF TG_OP = 'UPDATE' THEN
        IF NEW.address IS NOT DISTINCT FROM OLD.address
           AND NEW.road_address IS NOT DISTINCT FROM OLD.road_address THEN
            RETURN NEW;
        END IF;
    END IF;

    SELECT r.sido, r.sigungu
      INTO NEW.sido, NEW.sigungu
      FROM beenteum_derive_cafe_region(NEW.road_address, NEW.address) AS r;

    -- 주소 변경 시 이전 코드 재사용 금지. 향후 검증된 코드 연동 시 정책 확장.
    NEW.sigungu_code := NULL;
    RETURN NEW;
END;
$region$;

CREATE TRIGGER trg_cafes_sync_region
    BEFORE INSERT OR UPDATE OF address, road_address ON cafes
    FOR EACH ROW EXECUTE FUNCTION beenteum_sync_cafe_region();

-- 활성 카페 시·도/자치구 검색용 복합 부분 인덱스.
-- 조회 쿼리는 status = 'ACTIVE' AND sido = ... AND sigungu = ... 사용 권장.
CREATE INDEX idx_cafes_admin_region
    ON cafes (sido, sigungu)
    WHERE status = 'ACTIVE';
