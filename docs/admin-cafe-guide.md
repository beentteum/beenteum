# BEENTEUM 관리자 카페 관리 개발 가이드

기준일: 2026-12-12. 기준 dev `6bf77b2` + 관리자 카페 기능 및 V4 스키마 격리 변경사항(병합 전).

API 상세 계약은 [admin-cafe-api-guide.md](admin-cafe-api-guide.md), 공통 응답은 [COMMON_API_GUIDE.md](COMMON_API_GUIDE.md), 인증은 [auth-guide.md](auth-guide.md)를 참고한다.

## 1. 구현 범위

관리자 카페 현황 집계, 목록·검색·지역/등록 상태 필터·정렬·페이지네이션, 등록·상세·수정·논리 삭제, 대표/추가 이미지 관리, 공개 이미지 조회, 변경 이력 저장을 제공한다. 관리자 로그인은 공통 인증 API를 사용한다. 등록 상태 직접 변경 API 및 이력 조회 API는 구현 범위에 포함되지 않는다.

## 2. 구조

| 경로 | 역할 |
|---|---|
| `backend/src/main/java/com/beentteum/admin/controller/` | 관리자 카페/이미지 REST API, 공개 이미지 조회 |
| `admin/service/` | 카페 및 이미지 변경 트랜잭션, PATCH 병합 |
| `admin/repository/` | JDBC/PostGIS 조회 및 저장, 감사 스냅샷 |
| `admin/validation/` | 관리자 DB 권한 재검증, 요청 검증 |
| `admin/storage/`, `admin/config/` | 로컬 파일 저장 및 설정 |
| `com.beentteum.audit` | 공통 감사 로그 저장 |
| `frontend/src/features/admin-cafe/` | 페이지, 폼, API, Mock, 유틸리티 |
| `frontend/src/features/admin/` | 공통 관리자 접근 제어 및 레이아웃 |

의존 방향은 Controller → Service → Repository이며 공통 인증·감사 모듈을 재사용한다.

## 3. 실행 환경

JDK 21, Gradle Wrapper, Spring Boot 4.1.2, PostgreSQL/PostGIS, React/Vite. 공통 환경설정은 [backend-guide.md](backend-guide.md), [env.example](env.example)을 따른다. 실제 비밀번호나 토큰은 커밋하지 않는다.

Backend는 `backend/.env`에 공통 DB·Flyway·JWT·Redis·CORS 설정을 채운 뒤 실행한다. 로컬 DB를 미리 준비하며 Flyway 적용 권한을 확인한다.

```cmd
cd backend
gradlew.bat bootRun
```

기본 포트는 8080이다. 로컬 통합 검증에서는 8081을 사용했으며, 필요한 경우 `SERVER_PORT`로 지정한다. Frontend의 실제 Backend URL과 일치해야 한다.

Frontend는 `frontend/.env.example`을 참고하여 `.env.local`을 구성한다.

```dotenv
VITE_API_BASE_URL=http://localhost:8080
VITE_AUTH_API_ENABLED=true
VITE_ADMIN_CAFE_API_ENABLED=true
```

```cmd
cd frontend
npm install
npm run dev
```

`VITE_ADMIN_CAFE_API_ENABLED=false`는 개발 중 Mock 사용 설정이다. 운영 빌드에서는 실제 관리자 카페 API를 사용한다. 실제 인증도 함께 사용해야 실제 API 권한을 검증할 수 있다.

| 화면 | 경로 |
|---|---|
| 관리자 로그인 | `/admin/login` |
| 목록·집계 | `/admin/spaces` |
| 신규 등록 | `/admin/spaces/new` |
| 상세 | `/admin/spaces/:cafeId` |
| 수정 | `/admin/spaces/:cafeId/edit` |

관리자 계정은 DB에 ACTIVE/ADMIN 역할 및 BCrypt 해시가 설정되어 있어야 한다. 일반 회원의 관리자 권한 승격은 테스트 DB 이외에서 임의로 수행하지 않는다. FE `AdminRoute`는 접근 편의용이며 실제 권한은 Backend에서 판정한다.

## 4. DB Migration

`backend/src/main/resources/db/migration/` 아래 V1 초기 스키마, V2 인증/프로필, V3 비교 대상, V4 관리자 카페 확장 순으로 Flyway 적용한다. V4는 `cafes`의 전화번호·상세 주소·등록 상태·시각·지역, `cafe_space_info`의 좌석 구성·시설·방문 목적, `cafe_images` 및 관련 제약조건/인덱스를 추가한다.

- 기존 카페 등록 상태 NEEDS_UPDATE, 신규 PENDING. 활성 상태 ACTIVE/INACTIVE와 별개다.
- 서울 25개 자치구 파생은 DB Trigger가 담당한다. 도로명 우선, 불명확할 때 지번 보조. 명확한 비서울 도로명은 서울 지번으로 덮지 않는다. 코드 미확정은 null 유지.
- 기존 주소·좌표·행정동/상권 코드를 보존한다. 지역 필드 직접 입력은 허용하지 않는다.
- V4 지역 함수는 Flyway 대상 스키마에 생성된다. 파생/트리거 함수의 생성 시점 search_path 고정 및 독립 스키마 검증을 포함한다.
- 이미 적용된 V4의 체크섬은 임의로 repair하거나 수정하지 않는다. 공유 DB에 수정 전 V4가 적용되지 않았는지 DB 담당자와 확인한다. 적용됐다면 기존 migration 보존 및 후속 migration 전략을 합의한다. 로컬 검증은 신규 전용 DB를 사용했다.

## 5. 트랜잭션 및 Soft Delete

쓰기 요청은 관리자 회원 행을 먼저 잠그고 현재 역할과 상태를 재검증한 다음 활성 카페 행을 잠근다. 비교 대상 추가/개별 삭제는 해당 회원 행을 잠근 다음 관련 카페 행을 ID 오름차순으로 FOR SHARE 잠금한다. 관리자 카페는 FOR UPDATE를 사용한다.

카페 삭제는 INACTIVE 변경이며 카페·공간 정보·이미지 및 관련 원본 행을 보존한다. 관리자 목록·상세·공개 이미지와 사용자 검색·비교 조회에서 제외된다. 저장된 비교 목록도 비활성 카페를 숨기며 신규 추가는 404로 거부한다. 기존 비교 DB 행은 후속 정리 전까지 남을 수 있다. 카페 상세 및 즐겨찾기의 추가 변경은 별도 PR과 협의한다.

감사 기록은 `AuditLogService.record`(MANDATORY)를 이용하며 `target_type=CAFE`, CREATE/UPDATE/DEACTIVATE 및 전후 JSON을 저장한다. 이미지 작업은 UPDATE로 기록한다. 감사 로그 실패는 DB 변경 롤백 대상으로 처리한다.

## 6. 이미지 저장 정책

| 환경변수 | 기본값 |
|---|---|
| CAFE_IMAGE_UPLOAD_DIR | `./uploads/cafes` |
| CAFE_IMAGE_URL_PREFIX | `/uploads/cafes` |
| CAFE_IMAGE_MAX_FILE_SIZE | `5MB` |
| CAFE_IMAGE_MAX_REQUEST_SIZE | `6MB` |

대표 1장(sortOrder 0), 추가 최대 4장(1~4), JPG/JPEG/PNG/WEBP. UUID 파일명으로 저장하며 URL과 메타데이터를 DB에 기록한다. 확장자/MIME/헤더 일치 검증은 전체 이미지 디코딩이나 해상도 검사와 다르다. 기본값 변경 시 FE 검증과 저장소 제한도 함께 검토한다. URL prefix 변경 시 기존 DB URL 호환성 및 라우팅을 검토한다.

신규 파일은 DB 롤백 확정 시 정리, 교체·삭제의 기존 파일은 DB commit 이후 정리한다. 파일 정리 실패의 자동 재시도/고아 파일 청소는 미구현이다. 이미지 파일은 Git에 포함하지 않으며 운영 환경에는 영속 볼륨, 백업, 접근권한을 마련해야 한다.

카페 등록/수정과 이미지 작업은 여러 HTTP 요청으로 처리한다. 부분 성공이 가능하며 실패 후 자동 재시도하지 않는다. 상세 정보를 새로 조회하고 필요한 작업만 재실행한다.

## 7. 테스트 실행

일반 테스트 및 빌드 (backend 폴더):

```cmd
gradlew.bat test
gradlew.bat build
```

DB 전용 테스트는 일반 테스트에서 제외된다. 관리자 DB 테스트는 `beentteum_admin_cafe_test`라는 전용 DB, postgres 계정, `ADMIN_CAFE_TEST_DB_PASSWORD`를 사용한다. V1/V2/V4에 필요한 테이블과 PostGIS 및 이미지 없는 활성 카페 최소 2개 등 fixture가 있어야 한다. 팀원 DB 테스트는 별도 `beenteum_cafe_search_test` 및 `beenteum_test` 계정을 사용한 로컬 검증을 기준으로 한다. PostGIS가 public에 설치되어 있고 계정이 독립 스키마를 생성할 수 있어야 한다. 실제 비밀번호는 로컬 환경변수로만 설정한다.

각 팀원 테스트에는 다음 prefix의 `_DB_URL`, `_DB_USER`, `_DB_PASSWORD`를 설정한다.

| Prefix | Task |
|---|---|
| CAFE_SEARCH_TEST | cafeSearchPostgisTest |
| CAFE_COMPARISON_TEST | cafeComparisonPostgisTest |
| COMPARISON_ITEM_TEST | comparisonItemPostgresTest |
| FIELD_AUTH_TEST | fieldAuthPostgisTest |

비교 대상 테스트는 정확한 전용 DB URL 및 계정 검증 조건을 가진다. 운영/공유 DB로 실행하지 않는다.

```cmd
gradlew.bat adminCafePostgisTest adminCafeServicePostgisTest adminCafeImagePostgisTest adminCafeImageServicePostgisTest cafeSearchPostgisTest cafeComparisonPostgisTest comparisonItemPostgresTest fieldAuthPostgisTest --continue --console=plain
```

Frontend (frontend 폴더):

```cmd
npm run lint
npm run build
```

## 8. 검증 결과 및 잔여 확인

2026-12-12 로컬 로그 기준 JUnit 715건(일반 615, 관리자 DB 67, 팀원 DB 33), 실패·오류·skip 0. 실제 API/DB 스크립트 검사 71개 통과(동시 HTTP 요청 5회 포함). 수정 V4 신규 DB 적용, Backend bootJar, FE lint/build, 관리자 화면 등록·조회·수정·이미지 관리 검증 성공. 테스트들은 단계별로 실행됐고, 모든 항목을 동일한 신규 DB에서 실행한 것은 아니다.

PR 제출 전 팀 규칙에 따라 최종 `build` 확인, V4 공유 DB 적용 이력 및 번호 협의, 연승님 상세/즐겨찾기 추가 수정사항, 운영 이미지 저장소 정책을 확인한다. 동시 HTTP 요청은 실제 잠금 순서를 강제한 것이 아니며 모든 경합 상황의 무결성을 증명하지 않는다. 감사 로그 조회·등록 상태 변경 API는 별도 요구사항 협의 대상이다.
