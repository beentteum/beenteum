# BEENTEUM Backend 개발 가이드

Backend 공통 개발 기반(Spring Boot + Security + JWT + 환경설정) 사용법을 정리한 문서다.
비즈니스 기능(카페/제보/즐겨찾기 등)은 이 기반 위에서 각 담당자가 구현한다.

---

## 1. 개발환경 요구사항

| 항목 | 버전 / 비고 |
|------|------|
| JDK | 21 (Gradle toolchain 이 21 을 요구) |
| Gradle | 별도 설치 불필요. `backend/gradlew` (Wrapper, Gradle 9.9.1) 사용 |
| Spring Boot | 4.1.2 |
| PostgreSQL + PostGIS | **서버 실행(`bootRun`)에 필요.** 기동 시 Flyway 가 DB 에 접속해 마이그레이션을 적용한다. 로컬 DB 세팅은 DB 가이드 참고. 빌드·테스트(`./gradlew build`)는 DB 없이 가능 |
| Redis | 캐시 기능 구현 시 필요. 없어도 서버 기동은 가능 (Redis 사용 시점에 연결) |
| IDE | IntelliJ 권장. `backend/` 폴더를 Gradle 프로젝트로 열기 |

## 2. 프로젝트 실행 방법

```bash
cd backend
cp ../docs/env.example .env    # 값 채우기 (아래 4장 참고)
./gradlew bootRun              # Windows: gradlew.bat bootRun
```

- 기본 포트: `8080`
- 테스트: `./gradlew test`
- 빌드(테스트 포함): `./gradlew build` → `build/libs/backend-0.0.1-SNAPSHOT.jar`
- Jar 실행: `java -jar build/libs/backend-0.0.1-SNAPSHOT.jar` (backend 폴더에서 실행해야 `.env` 를 읽음)

필수 환경변수가 없으면 서버가 아래처럼 **누락된 변수 이름을 출력하고 종료**한다.

```text
java.lang.IllegalStateException: 필수 환경변수가 설정되지 않아 서버를 시작할 수 없습니다. (docs/env.example 참고)
  - spring.datasource.url <- Could not resolve placeholder 'DB_URL' in value "${DB_URL}"
  - jwt.secret <- Could not resolve placeholder 'JWT_SECRET' in value "${JWT_SECRET}"
```

> 서버를 실행하려면 로컬 PostgreSQL 이 켜져 있고 `DB_*`, `FLYWAY_*` 값이 실제 계정이어야 한다. 값이 틀리면 기동 중 `Unable to obtain connection from database` 오류로 멈춘다.
> `FLYWAY_USER` / `FLYWAY_PASSWORD` 를 빠뜨리면 오류에 `"${FLYWAY_USER}"` 가 그대로 찍힌다. `.env` 에 넣었는지 확인한다.
> DB 없이 확인할 수 있는 것은 빌드와 테스트(`./gradlew build`)뿐이다.

## 3. 폴더 / 패키지 구조

```text
beenteum/
├── backend/                         Spring Boot 프로젝트
│   ├── build.gradle.kts
│   └── src/
│       ├── main/java/com/beentteum/
│       │   ├── BeentteumBackendApplication.java
│       │   └── common/
│       │       ├── config/          공통 설정 (필수 환경변수 검사)
│       │       └── security/        Security, JWT, CORS, Role
│       ├── main/resources/
│       │   ├── application.yml          공통 설정
│       │   ├── application-local.yml    로컬
│       │   └── application-prod.yml     운영
│       └── test/                    테스트 (application-test.yml 포함)
├── docs/
│   ├── backend-guide.md             이 문서
│   ├── auth-guide.md                인증/권한 (JWT, Role)
│   └── env.example                  환경변수 예시
└── (frontend/)                      별도 Vite + React 프로젝트 (이번 셋업 범위 아님)
```

### 도메인 패키지 (모듈형 모놀리식)

빈 패키지/파일은 미리 만들지 않았다. 기능 개발을 시작할 때 아래 이름으로 만든다.

| 패키지 | 담당 영역 |
|--------|-----------|
| `com.beentteum.common` | 공통 설정, Security, (예정) 공통 Response/Error |
| `com.beentteum.auth` | 로그인/회원가입/토큰 발급 |
| `com.beentteum.user` | 사용자 정보 |
| `com.beentteum.cafe` | 카페 정보, 위치 검색(PostGIS) |
| `com.beentteum.congestion` | 혼잡도 집계/예상 혼잡도 |
| `com.beentteum.fieldauth` | 현장 인증 (QR, 위치) |
| `com.beentteum.report` | 혼잡도 제보 |
| `com.beentteum.favorite` | 즐겨찾기 |
| `com.beentteum.admin` | 관리자 기능 (`/api/admin/**`) |
| `com.beentteum.audit` | 감사 로그 |
| `com.beentteum.external` | Kakao Local API, 공공데이터 등 외부 API Client |

각 도메인 내부는 필요한 것만 만든다.

```text
com.beentteum.report/
├── controller/   @RestController - 요청/응답 변환만
├── service/      비즈니스 로직, @Transactional
├── repository/   Spring Data JPA Repository
├── dto/          요청/응답 DTO
└── entity/       JPA Entity (DB 담당 결과 확정 후)
```

의존 방향: `Controller → Service → Repository`. 다른 도메인의 데이터가 필요하면 그 도메인의 **Service** 를 호출한다(다른 도메인의 Repository 직접 호출 지양).

## 4. Spring Profile / 환경변수

| Profile | 사용 | 특징 |
|---------|------|------|
| `local` | 로컬 개발 (기본값) | Redis host `localhost`, CORS `http://localhost:5173` 기본값, SQL 로그 출력 |
| `prod` | 운영 서버 | 기본값 없음. 모든 필수 환경변수 직접 설정 |
| `test` | 자동 테스트 전용 | `src/test/resources/application-test.yml` 의 더미 값 사용 |

Profile 지정: 환경변수 `SPRING_PROFILES_ACTIVE=prod` (미지정 시 `local`).

환경변수 설정 방법 (택 1):
1. **`backend/.env` 파일** (로컬 권장): `docs/env.example` 을 복사해 값 입력. 서버가 자동으로 읽는다.
2. IntelliJ Run Configuration → Environment variables
3. OS / 컨테이너 환경변수 (운영)

| 변수 | local | prod | 설명 |
|------|-------|------|------|
| `DB_URL` | 필수 | 필수 | `jdbc:postgresql://host:5432/db` |
| `DB_USERNAME` | 필수 | 필수 | |
| `DB_PASSWORD` | 필수 | 필수 | |
| `FLYWAY_USER` | 필수 | 설정 없음 | 스키마 변경 권한 계정. 현재 `application-local.yml` 에만 설정되어 prod 는 `DB_*` 계정으로 마이그레이션 |
| `FLYWAY_PASSWORD` | 필수 | 설정 없음 | 위와 같음 |
| `REDIS_HOST` | 기본 localhost | 필수 | |
| `REDIS_PORT` | 기본 6379 | 기본 6379 | |
| `REDIS_PASSWORD` | 선택 | 선택 | |
| `JWT_SECRET` | 필수 | 필수 | Base64, 32byte 이상. `openssl rand -base64 32` |
| `JWT_ACCESS_TOKEN_EXPIRATION` | 기본 30m | 기본 30m | |
| `CORS_ALLOWED_ORIGINS` | 기본 http://localhost:5173 | 필수 | 콤마 구분 |
| `KAKAO_REST_API_KEY` | 선택 | 선택 | 기능 구현 시 필요 |
| `PUBLIC_DATA_SERVICE_KEY` | 선택 | 선택 | 기능 구현 시 필요 |
| `CAFE_IMAGE_UPLOAD_DIR` | 기본 ./uploads/cafes | 선택 | 이미지 저장 디렉터리 (운영은 영속 저장소 권장) |
| `CAFE_IMAGE_URL_PREFIX` | 기본 /uploads/cafes | 선택 | 이미지 공개 URL prefix |
| `CAFE_IMAGE_MAX_FILE_SIZE` | 기본 5MB | 선택 | multipart 파일 최대 크기 |
| `CAFE_IMAGE_MAX_REQUEST_SIZE` | 기본 6MB | 선택 | multipart 전체 요청 최대 크기 |

**Secret 규칙**
- 실제 값은 코드/yml/문서에 쓰지 않는다. `.env` 는 `.gitignore` 대상.
- `JWT_SECRET` 이 32byte 미만이면 서버 기동이 실패한다 (`WeakKeyException`).
- 필수 환경변수를 추가하면 `application.yml`, `RequiredEnvironmentValidator`, `docs/env.example`, 이 문서를 함께 수정한다.

## 5. 인증 / 권한 (JWT, USER / ADMIN)

JWT 구조, Authorization Header 사용법, 경로별 권한, 비회원 접근 규칙은 [auth-guide.md](auth-guide.md) 에 정리했다.

## 6. Redis 사용 계획

Redis 연결 설정(`spring.data.redis.*`)과 의존성만 준비돼 있다. 실제 Key 설계는 각 기능 담당자가 구현하면서 정한다.
SDD 기준 용도와 구현 위치:

| 용도 | 정책 | 구현 위치 |
|------|------|-----------|
| 현재 혼잡도 Cache | 최근 60분 VALID 제보 기반 계산 결과 | `congestion` |
| 최근 제보 | 카페별 최근 제보 조회 | `report` |
| 60분 중복 제보 방지 | 동일 회원 + 동일 카페 60분 이내 재제보 불가 (TTL 60분) | `report` |
| visitToken / FieldAuthSession | QR + GPS 100m 인증 성공 시 발급, TTL 15분, 성공 제보 1회 후 재사용 불가 | `fieldauth` |

- Redis 데이터는 만료/유실될 수 있다. 영구 보관이 필요한 데이터(제보 원본, 변경 이력)는 DB 에 저장한다.
- 정확한 GPS 좌표는 Redis/DB 어디에도 영구 저장하지 않는다.
- 사용은 Spring Boot 가 자동 등록하는 `StringRedisTemplate` 을 주입받는 것으로 시작한다.

## 7. 신규 Backend 기능 추가 시 권장 위치

| 만들 것 | 위치 | URL |
|---------|------|-----|
| 인증 API | `auth.controller`, `auth.service` | `/api/auth/signup`, `/login`, `/admin/login`, `/me` |
| 카페 조회 API | `cafe.controller`, `cafe.service`, `cafe.repository` | `/api/cafes/...` |
| 혼잡도 제보 | `report.*` | `/api/reports/...` |
| 즐겨찾기 | `favorite.*` | `/api/favorites/...` |
| 관리자 기능 | `admin.*` | `/api/admin/...` (ADMIN) |
| Kakao/공공데이터 Client | `external.kakao`, `external.publicdata` | - |
| 설정 Bean | 해당 도메인 `config/` 또는 `common.config` | - |

- 설정값은 `application.yml` 에 추가하고 `@ConfigurationProperties` record 로 받는다 (예: `JwtProperties`).
  `@ConfigurationPropertiesScan` 이 켜져 있어 record 를 만들면 자동 등록된다.
- 외부 API Key 는 이미 `external.kakao.rest-api-key`, `external.public-data.service-key` 로 준비돼 있다.

## 8. 다른 담당자 결과가 나온 뒤 연결할 부분

### DB / ERD 담당 결과 이후

- [ ] `DB_URL` / `DB_USERNAME` / `DB_PASSWORD` 값 공유 → 각자 `.env` 에 설정
- [ ] 도메인별 `entity` 작성 (PostGIS 컬럼은 `org.locationtech.jts.geom.Point` 등, `hibernate-spatial` 이미 포함)
- [ ] `Role` enum 값과 사용자 권한 컬럼 값 일치시키기 (`common/security/Role.java` TODO)
- [ ] 로그인 구현: `auth.service` 에서 사용자 조회/비밀번호 검증 후 `JwtTokenProvider.createAccessToken(userId, role)` 호출 (`JwtTokenProvider` TODO)
  - 비밀번호 저장 시 `PasswordEncoder` Bean(BCrypt 등)을 이때 추가
- [x] 스키마 관리: Flyway 도입 (`db/migration/V1__init_schema.sql`, `ddl-auto: none` 유지). 변경은 `V2__...sql` 로 추가 ([git-convention.md](git-convention.md) 8장)
- [ ] `application.yml` 의 `allow_jdbc_metadata_access: false` 유지 여부 재검토
  (Flyway 가 기동 시 DB 에 접속하므로 서버는 이미 DB 없이 뜨지 않는다. 이 설정은 Hibernate 의 추가 메타데이터 조회만 막는다)
- [ ] `FLYWAY_USER` 미설정 시 오류가 불친절한 점 개선 (`application-local.yml` 에 기본값 `${FLYWAY_USER:${DB_USERNAME}}` 또는 필수 환경변수 검사에 추가)

### 공통 Response / Error 규격

- [x] 공통 응답/예외(`ApiResponse`, `ErrorCode`, `GlobalExceptionHandler`)는 `dev` 에 반영됨. 사용법은 `docs/COMMON_API_GUIDE.md`
- [x] Security 401/403 응답을 같은 규격으로 연동함 (`SecurityErrorHandler`, [auth-guide.md](auth-guide.md) 4장)

### Frontend 이후

- [ ] 운영 Frontend 주소 확정 → 운영 서버 `CORS_ALLOWED_ORIGINS` 에 설정
- [ ] Vite 개발 서버 포트가 5173 이 아니면 로컬 `.env` 의 `CORS_ALLOWED_ORIGINS` 변경
- [ ] Frontend 에서 토큰 저장 위치와 401 처리(재로그인) 흐름 합의

### 배포 (Docker / OCI / Nginx) 이후

- [ ] Dockerfile, 운영 환경변수 주입 방식 결정
- [ ] Nginx 뒤에서 실행 시 `server.forward-headers-strategy` 설정 검토
- [ ] 헬스체크 Endpoint 필요 시 `spring-boot-starter-actuator` 추가 + `PUBLIC_ENDPOINTS` 등록

## 9. 관리자 카페 관리

- 기능별 실행·저장·트랜잭션 정책: [admin-cafe-guide.md](admin-cafe-guide.md)
- 상세 API 계약: [admin-cafe-api-guide.md](admin-cafe-api-guide.md)
- 일반 `test`/`build`와 PostgreSQL/PostGIS 전용 DB 테스트는 구분한다. DB 전용 테스트는 전용 Gradle task로 실행한다.
- V3/V4 마이그레이션 및 이미지 저장소 사용 시 기존 DB 마이그레이션 이력과 저장 경로를 먼저 확인한다. 적용된 migration을 임의 수정하거나 운영 DB에서 테스트하지 않는다.
