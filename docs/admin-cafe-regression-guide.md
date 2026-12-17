# 관리자 카페 회귀 테스트 가이드

검증 기준: 2026-12-17, `fix/admin-cafe-test-stability/seonwoo` (dev 기준 f0881cc). 운영 코드 및 V1~V4 SQL 변경 없이 테스트 환경과 검증 범위를 개선한다.

## 1. 환경 및 DB 분리

JDK 21, 프로젝트 Gradle Wrapper, PostgreSQL/PostGIS 및 기존 백엔드 로컬 설정을 준비한다. Windows 검증 환경은 PostgreSQL 18.7, PostGIS 3.7.0, Java 21.0.9였다. macOS는 변경 후 재검증이 필요하다.

| 용도 | DB | 계정 |
|---|---|---|
| 관리자 Repository/Service/이미지 DB 테스트 | `beentteum_admin_cafe_regression_test` | `beenteum_admin_test` |
| 기존 검색·비교·현장 인증 및 Migration/교차 동시성 테스트 | `beenteum_cafe_search_test` | `beenteum_test` |

두 DB 모두 로컬 전용이다. 관리자 DB는 빈 서비스 테이블에서 시작하며 별도 카페 등록은 필요하지 않다. 기존 검색/비교 테스트 DB는 기존 팀 가이드에 따라 준비한다. 비교 대상, Migration 및 교차 동시성 테스트에는 public의 PostGIS 및 임시 스키마를 생성할 수 있는 DB CREATE 권한이 필요하다. 관리자 제한 계정에는 그 권한을 부여하지 않는다. 기존 DB의 데이터 또는 권한을 임의로 변경하지 않는다.

## 2. 관리자 전용 DB 최초 구성

아래 명령은 새 로컬 전용 DB 및 역할이 존재하지 않을 때만 실행한다. 이미 존재하면 삭제하거나 재생성하지 말고 소유자, 권한, Migration 이력을 확인한다. psql에서 관리자 계정으로 `postgres` DB에 연결한다 (`psql -h localhost -p 5432 -U postgres -d postgres -W`).

```sql
CREATE ROLE beenteum_admin_test WITH LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOREPLICATION NOBYPASSRLS;
\password beenteum_admin_test
CREATE DATABASE beentteum_admin_cafe_regression_test OWNER postgres;
\c beentteum_admin_cafe_regression_test
CREATE EXTENSION IF NOT EXISTS postgis;
REVOKE ALL ON DATABASE beentteum_admin_cafe_regression_test FROM PUBLIC;
GRANT CONNECT ON DATABASE beentteum_admin_cafe_regression_test TO beenteum_admin_test;
REVOKE CREATE ON SCHEMA public FROM PUBLIC;
\q
```

### Flyway 적용 (Windows PowerShell)

`backend`에서 별도 PowerShell 세션을 열어 다음을 실행한다. 기존 로컬 프로필의 JWT 등 필수 설정도 준비한다. 비밀번호는 postgres의 비밀번호다. URL 두 곳 모두 신규 DB인지 확인하고 실행한다.

```powershell
$env:SPRING_PROFILES_ACTIVE = 'local'
$env:SERVER_PORT = '8082'
$env:SPRING_DATASOURCE_URL = 'jdbc:postgresql://localhost:5432/beentteum_admin_cafe_regression_test'
$env:SPRING_DATASOURCE_USERNAME = 'postgres'
$p = Read-Host 'PostgreSQL administrator password' -AsSecureString
$env:SPRING_DATASOURCE_PASSWORD = [System.Net.NetworkCredential]::new('', $p).Password
$env:SPRING_FLYWAY_URL = $env:SPRING_DATASOURCE_URL
$env:SPRING_FLYWAY_USER = 'postgres'
$env:SPRING_FLYWAY_PASSWORD = $env:SPRING_DATASOURCE_PASSWORD
$env:SPRING_FLYWAY_ENABLED = 'true'
$env:SPRING_FLYWAY_CLEAN_DISABLED = 'true'
$env:SPRING_FLYWAY_BASELINE_ON_MIGRATE = 'true'
$env:SPRING_FLYWAY_BASELINE_VERSION = '0'
$env:CAFE_IMAGE_UPLOAD_DIR = './uploads/admin-cafe-regression-test/cafes'
.\gradlew.bat bootRun --console=plain
```

V1~V4 적용 및 서버 시작을 확인하고 Ctrl+C로 종료한다. 이 전용 PowerShell 창을 닫아 관리자 비밀번호와 임시 설정을 제거한다. Baseline 0은 신규 전용 DB에만 사용한다. 실제 Windows 검증에서는 baseline 마커 없이 V1~V4가 모두 적용됐다.

### Flyway 적용 (macOS zsh 예시, 변경 후 미검증)

`backend`에서 별도 터미널을 사용한다.

```zsh
export SPRING_PROFILES_ACTIVE=local SERVER_PORT=8082
export SPRING_DATASOURCE_URL=jdbc:postgresql://localhost:5432/beentteum_admin_cafe_regression_test
export SPRING_DATASOURCE_USERNAME=postgres
read -rs 'SPRING_DATASOURCE_PASSWORD?PostgreSQL administrator password: '; echo
export SPRING_DATASOURCE_PASSWORD
export SPRING_FLYWAY_URL="$SPRING_DATASOURCE_URL" SPRING_FLYWAY_USER=postgres
export SPRING_FLYWAY_PASSWORD="$SPRING_DATASOURCE_PASSWORD"
export SPRING_FLYWAY_ENABLED=true SPRING_FLYWAY_CLEAN_DISABLED=true
export SPRING_FLYWAY_BASELINE_ON_MIGRATE=true SPRING_FLYWAY_BASELINE_VERSION=0
export CAFE_IMAGE_UPLOAD_DIR=./uploads/admin-cafe-regression-test/cafes
./gradlew bootRun --console=plain
```

정상 시작 후 Ctrl+C, 해당 터미널 종료. `postgres`가 아닌 로컬 관리자 역할을 사용하는 환경은 관리자 연결 설정 및 DB 소유자를 해당 역할에 맞춰야 한다. 테스트 계정 및 테스트 DB 이름은 코드의 고정 검증 조건을 따른다.

### 제한 권한 부여

관리자 계정으로 신규 테스트 DB에 다시 접속한다. Migration 이력 1~4가 모두 성공인지 먼저 확인한다.

```sql
SELECT current_database(), current_user;
SELECT version, success FROM public.flyway_schema_history ORDER BY installed_rank;
BEGIN;
GRANT USAGE ON SCHEMA public TO beenteum_admin_test;
GRANT SELECT, INSERT, UPDATE, DELETE ON TABLE
    public.users, public.cafes, public.cafe_space_info,
    public.cafe_images, public.admin_audit_logs TO beenteum_admin_test;
GRANT SELECT ON TABLE public.flyway_schema_history TO beenteum_admin_test;
GRANT USAGE, SELECT ON ALL SEQUENCES IN SCHEMA public TO beenteum_admin_test;
COMMIT;
```

이 권한 조합으로 Windows 관리자 DB 테스트 67건을 통과했다. 시퀀스 권한은 전용 스키마 전체에 부여하는 구성으로, 개별 시퀀스 최소화까지 검증한 것은 아니다. 비밀번호는 저장소, `.env.example`, PR, 채팅 또는 로그에 기록하지 않는다. 역할의 다른 DB 접속 가능성은 PostgreSQL의 기존 PUBLIC CONNECT 설정에 따라 달라지며, 테스트 코드의 URL 및 실제 접속 신원 검증과는 별개다.

## 3. 테스트 환경변수

관리자 접속 헬퍼는 localhost 및 정확한 DB/계정 이름, public 스키마, 제한 역할 속성, PostGIS와 성공한 V1~V4 이력을 검증한다. 비밀번호는 각 개발자가 설정한 값이다.

| 환경변수 접두사 (`_TEST_DB_URL`, `_TEST_DB_USER`, `_TEST_DB_PASSWORD` 추가) | URL | USER |
|---|---|---|
| ADMIN_CAFE | `jdbc:postgresql://localhost:5432/beentteum_admin_cafe_regression_test` | `beenteum_admin_test` |
| CAFE_SEARCH, CAFE_COMPARISON, FIELD_AUTH, COMPARISON_ITEM | `jdbc:postgresql://localhost:5432/beenteum_cafe_search_test` | `beenteum_test` |

Windows PowerShell (`backend`에서 실행):

```powershell
$env:ADMIN_CAFE_TEST_DB_URL = 'jdbc:postgresql://localhost:5432/beentteum_admin_cafe_regression_test'
$env:ADMIN_CAFE_TEST_DB_USER = 'beenteum_admin_test'
$p = Read-Host 'Admin test password' -AsSecureString
$env:ADMIN_CAFE_TEST_DB_PASSWORD = [System.Net.NetworkCredential]::new('', $p).Password
$env:COMPARISON_ITEM_TEST_DB_URL = 'jdbc:postgresql://localhost:5432/beenteum_cafe_search_test'
$env:COMPARISON_ITEM_TEST_DB_USER = 'beenteum_test'
$p = Read-Host 'Comparison test password' -AsSecureString
$env:COMPARISON_ITEM_TEST_DB_PASSWORD = [System.Net.NetworkCredential]::new('', $p).Password
foreach ($prefix in @('CAFE_SEARCH','CAFE_COMPARISON','FIELD_AUTH')) {
    foreach ($suffix in @('URL','USER','PASSWORD')) {
        [Environment]::SetEnvironmentVariable("${prefix}_TEST_DB_${suffix}", [Environment]::GetEnvironmentVariable("COMPARISON_ITEM_TEST_DB_${suffix}"), 'Process')
    }
}
Remove-Variable p -ErrorAction SilentlyContinue
```

macOS zsh (`backend`에서 실행, 변경 후 미검증):

```zsh
export ADMIN_CAFE_TEST_DB_URL=jdbc:postgresql://localhost:5432/beentteum_admin_cafe_regression_test
export ADMIN_CAFE_TEST_DB_USER=beenteum_admin_test
read -rs 'ADMIN_CAFE_TEST_DB_PASSWORD?Admin test password: '; echo
export ADMIN_CAFE_TEST_DB_PASSWORD
export COMPARISON_ITEM_TEST_DB_URL=jdbc:postgresql://localhost:5432/beenteum_cafe_search_test
export COMPARISON_ITEM_TEST_DB_USER=beenteum_test
read -rs 'COMPARISON_ITEM_TEST_DB_PASSWORD?Comparison test password: '; echo
export COMPARISON_ITEM_TEST_DB_PASSWORD
for prefix in CAFE_SEARCH CAFE_COMPARISON FIELD_AUTH; do
  export "${prefix}_TEST_DB_URL=$COMPARISON_ITEM_TEST_DB_URL"
  export "${prefix}_TEST_DB_USER=$COMPARISON_ITEM_TEST_DB_USER"
  export "${prefix}_TEST_DB_PASSWORD=$COMPARISON_ITEM_TEST_DB_PASSWORD"
done
```

## 4. 전체 회귀 테스트

Windows에서는 `gradlew.bat`, macOS에서는 `./gradlew`를 사용한다. `backend` 기준:

```powershell
.\gradlew.bat clean build cafeSearchPostgisTest cafeComparisonPostgisTest fieldAuthPostgisTest comparisonItemPostgresTest adminCafePostgisTest adminCafeServicePostgisTest adminCafeImagePostgisTest adminCafeImageServicePostgisTest adminCafeMigrationUpgradeTest adminCafeComparisonConcurrencyTest --console=plain --no-parallel
```

```zsh
./gradlew clean build cafeSearchPostgisTest cafeComparisonPostgisTest fieldAuthPostgisTest comparisonItemPostgresTest adminCafePostgisTest adminCafeServicePostgisTest adminCafeImagePostgisTest adminCafeImageServicePostgisTest adminCafeMigrationUpgradeTest adminCafeComparisonConcurrencyTest --console=plain --no-parallel
```

일반 `test`는 `db` 태그를 제외한다. DB 테스트는 위의 전용 Task로 실행한다. 테스트 결과는 `build/test-results/<task>/TEST-*.xml`, HTML은 `build/reports/tests/<task>`에서 확인한다. `clean` 전에 백업한다.

| Task | Windows 통과 수 |
|---|---:|
| test | 616 |
| cafeSearchPostgisTest | 5 |
| cafeComparisonPostgisTest | 3 |
| fieldAuthPostgisTest | 7 |
| comparisonItemPostgresTest | 18 |
| adminCafePostgisTest | 10 |
| adminCafeServicePostgisTest | 7 |
| adminCafeImagePostgisTest | 31 |
| adminCafeImageServicePostgisTest | 19 |
| adminCafeMigrationUpgradeTest | 1 |
| adminCafeComparisonConcurrencyTest | 6 |
| 합계 | 723 |

Windows XML 재집계에서는 `XmlDocument.Load()`로 파일을 직접 읽어 UTF-8 선언을 인식시키는 것이 안전하다. 한글 테스트 이름을 기본 코드페이지로 읽지 않는다.

## 5. 테스트 후 검증

관리자 테스트 계정으로 전용 DB 접속 후 실행한다.

```sql
SELECT current_database(), current_user;
SELECT rolname, rolsuper, rolcreatedb, rolcreaterole, rolreplication, rolbypassrls
FROM pg_roles WHERE rolname = current_user;
SELECT has_schema_privilege(current_user,'public','CREATE') AS schema_create,
       has_database_privilege(current_user,current_database(),'CREATE') AS database_create,
       has_table_privilege(current_user,'public.flyway_schema_history','SELECT') AS migration_read,
       has_table_privilege(current_user,'public.flyway_schema_history','UPDATE') AS migration_update,
       has_table_privilege(current_user,'public.flyway_schema_history','DELETE') AS migration_delete;
SELECT 'users' AS table_name, count(*) FROM users
UNION ALL SELECT 'cafes', count(*) FROM cafes
UNION ALL SELECT 'cafe_space_info', count(*) FROM cafe_space_info
UNION ALL SELECT 'cafe_images', count(*) FROM cafe_images
UNION ALL SELECT 'admin_audit_logs', count(*) FROM admin_audit_logs;
SELECT version, success FROM flyway_schema_history ORDER BY installed_rank;
```

기대: 역할의 특권 플래그 모두 false, 위 권한 조회 순서대로 false/false/true/false/false, 대상 5개 테이블 0건, Migration 1~4 성공.

기존 비교 DB에서 아래 쿼리 실행:

```sql
SELECT nspname FROM pg_namespace
WHERE nspname ~ '^(admin_cafe_(upgrade|cross)_|comparison_item_)'
ORDER BY nspname;
```

기대: 0개. 실패 시 남은 스키마와 로그의 원인을 확인하고 타 개발자 스키마나 기존 public 테이블을 일괄 삭제하지 않는다.

## 6. macOS 이미지 저장소 검증

`LocalCafeImageStorageTest`는 JUnit 임시 경로의 `toRealPath()` 결과를 사용한다. macOS의 `/var` → `/private/var` 등 시스템 별칭 때문에 정상 테스트가 실패하던 문제를 테스트 경로에서 해결한다. 운영 코드의 심볼릭 링크 차단 정책은 유지한다. 심볼릭 링크 생성이 가능한 환경에서는 신규 차단 테스트도 실행되어야 한다.

macOS 검증은 먼저 임시 경로 강제 지정 없이 실행한다:

```zsh
./gradlew test --tests '*LocalCafeImageStorageTest' --rerun-tasks --console=plain
```

기대: 59건, 실패/오류/Skip 0. 이후 전체 회귀를 실행한다. 실패 시 실제 임시 경로와 OS/JDK 버전 및 XML을 공유한다. 임시 경로 우회 실행은 진단 용도이며 기본 환경에서의 통과를 대체하지 않는다.

## 7. 검증 기록과 한계

- Windows 전체 회귀: 2026-12-17, 723/723, 실패/오류/Skip 0, 11개 Task, 종료 코드 0, 3분 41초. 별도 `clean build` 및 실행용 JAR 생성도 성공.
- 관리자 DB Fixture 자체 생성 및 정리, 제한 계정으로 67건 통과.
- V3→V4: 기존 12개 테이블의 Fixture 보존, 6개 카페 지역 Backfill, 제약조건/트리거/재실행 검증.
- 교차 동시성: 추가/수정, 추가/비활성화, 정리/수정의 양방향 순서 6건. 실제 DB 잠금 대기 확인, 테스트 트랜잭션으로 실행 순서 제어, 초기 관리자 접근 검증 Mock 사용. HTTP 및 모든 가능한 동시성 조합을 검증한 것은 아니다.
- 최종 관리자 DB 대상 5개 테이블 잔여 데이터 0건, 대상 임시 스키마 0개, V1~V4 이력 보존.
- 실제 운영 데이터 전체 및 macOS 변경 후 실행은 미검증. macOS 결과를 PR 리뷰에서 추가 확인한다.
- 종료 후 전용 테스트 터미널을 닫거나 환경변수를 제거한다. 원본 XML에는 테스트 로그가 포함될 수 있으므로 외부 공유 전 민감정보를 검토한다.
