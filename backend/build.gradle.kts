plugins {
    java
    id("org.springframework.boot") version "4.1.2"
    id("io.spring.dependency-management") version "1.1.7"
}

group = "com.beentteum"
version = "0.0.1-SNAPSHOT"

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(21)
    }
}

repositories {
    mavenCentral()
}

val jjwtVersion = "0.13.0"

dependencies {
    // Web(REST API) / 입력값 검증
    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation("org.springframework.boot:spring-boot-starter-validation")

    // 인증/인가: Spring Security + JWT(jjwt)
    implementation("org.springframework.boot:spring-boot-starter-security")
    implementation("io.jsonwebtoken:jjwt-api:$jjwtVersion")
    runtimeOnly("io.jsonwebtoken:jjwt-impl:$jjwtVersion")
    runtimeOnly("io.jsonwebtoken:jjwt-jackson:$jjwtVersion")

    // DB: PostgreSQL + PostGIS
    // hibernate-spatial = PostGIS geometry 타입 매핑, 버전은 Boot BOM 관리
    implementation("org.springframework.boot:spring-boot-starter-data-jpa")
    implementation("org.hibernate.orm:hibernate-spatial")
    runtimeOnly("org.postgresql:postgresql")

    // DB Migration: Flyway
    implementation("org.springframework.boot:spring-boot-starter-flyway")
    runtimeOnly("org.flywaydb:flyway-database-postgresql")

    // Cache: Redis
    implementation("org.springframework.boot:spring-boot-starter-data-redis")

    testImplementation("org.springframework.boot:spring-boot-starter-data-jpa-test")
    testImplementation("org.springframework.boot:spring-boot-starter-data-redis-test")
    testImplementation("org.springframework.boot:spring-boot-starter-security-test")
    testImplementation("org.springframework.boot:spring-boot-starter-validation-test")
    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}


// ==================================================
// PostgreSQL/PostGIS 전용 테스트 Task
// ==================================================

val cafeSearchPostgisTask = "cafeSearchPostgisTest"

val cafeComparisonPostgisTask = "cafeComparisonPostgisTest"

val fieldAuthPostgisTask = "fieldAuthPostgisTest"

val comparisonItemPostgresTask = "comparisonItemPostgresTest"

val adminCafePostgisTask = "adminCafePostgisTest"

val adminCafeServicePostgisTask = "adminCafeServicePostgisTest"

val adminCafeImagePostgisTask = "adminCafeImagePostgisTest"

val adminCafeImageServicePostgisTask = "adminCafeImageServicePostgisTest"

val adminReportPostgresTask = "adminReportPostgresTest"


// ==================================================
// 일반 테스트에서 실제 DB 테스트 제외
// ==================================================

tasks.withType<Test>().matching {
    it.name != cafeSearchPostgisTask &&
    it.name != cafeComparisonPostgisTask &&
    it.name != fieldAuthPostgisTask &&
    it.name != comparisonItemPostgresTask &&
    it.name != adminCafePostgisTask &&
    it.name != adminCafeServicePostgisTask &&
    it.name != adminCafeImagePostgisTask &&
    it.name != adminCafeImageServicePostgisTask &&
    it.name != adminReportPostgresTask &&
    it.name != "adminCafeMigrationUpgradeTest" &&
    it.name != "adminCafeComparisonConcurrencyTest"
}.configureEach {
    useJUnitPlatform {
        excludeTags("db")
    }
}


// ==================================================
// 카페 검색 Repository DB 테스트
// ==================================================

tasks.register<Test>(cafeSearchPostgisTask) {
    description = "Runs cafe search integration tests against a dedicated PostgreSQL/PostGIS database."

    group = "verification"

    testClassesDirs = sourceSets["test"].output.classesDirs

    classpath = sourceSets["test"].runtimeClasspath

    filter {
        includeTestsMatching(
            "com.beentteum.cafe.repository.CafeSearchPostgisTest"
        )
    }

    useJUnitPlatform {
        includeTags("db")
    }

    outputs.upToDateWhen { false }
}


// ==================================================
// 카페 비교 Repository DB 테스트
// ==================================================

tasks.register<Test>(cafeComparisonPostgisTask) {
    description = "Runs cafe comparison integration tests against a dedicated PostgreSQL/PostGIS database."

    group = "verification"

    testClassesDirs = sourceSets["test"].output.classesDirs

    classpath = sourceSets["test"].runtimeClasspath

    filter {
        includeTestsMatching(
            "com.beentteum.cafe.repository.CafeComparisonPostgisTest"
        )
    }

    useJUnitPlatform {
        includeTags("db")
    }

    outputs.upToDateWhen { false }
}


// ==================================================
// QR + GPS 현장 인증 Repository DB 테스트
// ==================================================

tasks.register<Test>(fieldAuthPostgisTask) {
    description = "Runs field auth (QR + GPS) integration tests against a dedicated PostgreSQL/PostGIS database."

    group = "verification"

    testClassesDirs = sourceSets["test"].output.classesDirs

    classpath = sourceSets["test"].runtimeClasspath

    filter {
        includeTestsMatching(
            "com.beentteum.fieldauth.repository.FieldAuthPostgisTest"
        )
    }

    useJUnitPlatform {
        includeTags("db")
    }

    outputs.upToDateWhen { false }
}


// ==================================================
// 관리자 카페 Repository DB 테스트
// ==================================================

tasks.register<Test>(adminCafePostgisTask) {
    description = "Runs admin cafe integration tests against a dedicated PostgreSQL/PostGIS database."

    group = "verification"

    testClassesDirs = sourceSets["test"].output.classesDirs

    classpath = sourceSets["test"].runtimeClasspath

    filter {
        includeTestsMatching(
            "com.beentteum.admin.repository.AdminCafeRepositoryPostgisTest"
        )
    }

    useJUnitPlatform {
        includeTags("db")
    }

    outputs.upToDateWhen { false }
}


// ==================================================
// 관리자 카페 Service 트랜잭션 DB 테스트
// ==================================================

tasks.register<Test>(adminCafeServicePostgisTask) {
    description = "Runs admin cafe service transaction tests against a dedicated PostgreSQL/PostGIS database."

    group = "verification"

    testClassesDirs = sourceSets["test"].output.classesDirs

    classpath = sourceSets["test"].runtimeClasspath

    filter {
        includeTestsMatching(
            "com.beentteum.admin.service.AdminCafeServicePostgisTest"
        )
    }

    useJUnitPlatform {
        includeTags("db")
    }

    outputs.upToDateWhen { false }
}


// ==================================================
// 관리자 카페 이미지 Repository DB 테스트
// ==================================================

tasks.register<Test>(adminCafeImagePostgisTask) {
    description = "Runs admin cafe image repository integration tests against a dedicated PostgreSQL/PostGIS database."

    group = "verification"

    testClassesDirs = sourceSets["test"].output.classesDirs

    classpath = sourceSets["test"].runtimeClasspath

    filter {
        includeTestsMatching(
            "com.beentteum.admin.repository.AdminCafeImageRepositoryPostgisTest"
        )
    }

    useJUnitPlatform {
        includeTags("db")
    }

    outputs.upToDateWhen { false }
}


// ==================================================
// 관리자 카페 이미지 Service 트랜잭션 DB 테스트
// ==================================================

tasks.register<Test>(adminCafeImageServicePostgisTask) {
    description = "Runs admin cafe image service transaction and file compensation integration tests."

    group = "verification"

    testClassesDirs = sourceSets["test"].output.classesDirs

    classpath = sourceSets["test"].runtimeClasspath

    filter {
        includeTestsMatching(
            "com.beentteum.admin.service.AdminCafeImageServicePostgisTest"
        )
    }

    useJUnitPlatform {
        includeTags("db")
    }

    outputs.upToDateWhen { false }
}

tasks.register<Test>(comparisonItemPostgresTask) {
    description = "Runs comparison item integration tests against a dedicated PostgreSQL/PostGIS database."
    group = "verification"
    testClassesDirs = sourceSets["test"].output.classesDirs
    classpath = sourceSets["test"].runtimeClasspath
    filter {
        includeTestsMatching("com.beentteum.cafe.repository.ComparisonItemPostgresTest")
        includeTestsMatching("com.beentteum.cafe.repository.ComparisonItemBootTransactionTest")
    }
    useJUnitPlatform {
        includeTags("db")
    }
    outputs.upToDateWhen { false }
}

tasks.register<Test>(adminReportPostgresTask) {
    description = "Runs admin report SQL tests against a migrated database (DB_URL, DB_USERNAME, DB_PASSWORD)."
    group = "verification"
    testClassesDirs = sourceSets["test"].output.classesDirs
    classpath = sourceSets["test"].runtimeClasspath
    filter {
        includeTestsMatching("com.beentteum.admin.report.AdminReportPostgresTest")
        includeTestsMatching("com.beentteum.admin.report.AdminConsolePostgresTest")
    }
    useJUnitPlatform {
        includeTags("db")
    }
    outputs.upToDateWhen { false }
}

// Explicit DB-only test: V3 fixtures followed by the real V4 migration.
tasks.register<Test>("adminCafeMigrationUpgradeTest") {
    description = "Verifies V3 legacy data preservation and V4 region backfill in an isolated schema."
    group = "verification"
    testClassesDirs = sourceSets["test"].output.classesDirs
    classpath = sourceSets["test"].runtimeClasspath
    filter { includeTestsMatching("com.beentteum.admin.migration.AdminCafeMigrationUpgradeTest") }
    useJUnitPlatform { includeTags("db") }
    outputs.upToDateWhen { false }
}

// Real cross-service transaction and row-lock regression tests.
tasks.register<Test>("adminCafeComparisonConcurrencyTest") {
    description = "Verifies administrator and comparison item service concurrency in isolated PostgreSQL schemas."
    group = "verification"
    testClassesDirs = sourceSets["test"].output.classesDirs
    classpath = sourceSets["test"].runtimeClasspath
    filter { includeTestsMatching("com.beentteum.admin.service.AdminCafeComparisonConcurrencyTest") }
    useJUnitPlatform { includeTags("db") }
    outputs.upToDateWhen { false }
}
