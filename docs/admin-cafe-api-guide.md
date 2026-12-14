# BEENTEUM 관리자 공간 정보 관리 API 명세서

- 담당: 장선우
- 기준일: 2026-12-12
- 버전: v1.2 (V3/V4 통합 및 로컬 검증 반영)
- 기준: dev `6bf77b2` + 관리자 기능 변경사항 및 STEP 96 V4 스키마 격리 수정. 아직 dev 병합 전.
- 개발 서버: `http://localhost:8081` (현재 로컬 환경), 팀 기본 포트 8080과 구분
- FE 경로: `/admin/spaces/**`; BE 경로: `/api/admin/cafes/**` (변경 없음)

## 1. API 목록

| ID | Method | Endpoint | 성공 HTTP | 권한 |
|---|---|---|---:|---|
| AC-01 | GET | `/api/admin/cafes/summary` | 200 | ADMIN |
| AC-02 | GET | `/api/admin/cafes` | 200 | ADMIN |
| AC-03 | GET | `/api/admin/cafes/{cafeId}` | 200 | ADMIN |
| AC-04 | POST | `/api/admin/cafes` | 201 | ADMIN |
| AC-05 | PATCH | `/api/admin/cafes/{cafeId}` | 200 | ADMIN |
| AC-06 | DELETE | `/api/admin/cafes/{cafeId}` | 200 | ADMIN |
| AC-07 | POST | `/api/admin/cafes/{cafeId}/images` | 201 | ADMIN |
| AC-08 | PUT | `/api/admin/cafes/{cafeId}/images/{imageId}` | 200 | ADMIN |
| AC-09 | DELETE | `/api/admin/cafes/{cafeId}/images/{imageId}` | 200 | ADMIN |
| AC-10 | GET | `/uploads/cafes/{cafeId}/{filename}` | 200 | 공개 GET (SecurityConfig 기준) |

## 2. 공통 규칙

- 관리자 API: `Authorization: Bearer {accessToken}`. JWT principal은 사용자 ID 문자열로 해석하며 현재 DB의 계정 존재, ACTIVE 상태, ADMIN 역할을 재검증한다.
- POST/PATCH 카페: `Content-Type: application/json`. 이미지 POST/PUT: `multipart/form-data` (클라이언트가 boundary 포함 헤더를 생성하도록 한다).
- `cafeId`, `imageId` 경로 값은 양의 Java long 정수. 응답 ID는 문자열이다.
- 시간 응답은 DTO `Instant`이며 아래 예시는 ISO 8601 UTC 표현이다. 실제 값은 서버 응답을 기준으로 사용한다.
- 성공 응답은 `ApiResponse.success(data)`를 사용하며 공통 envelope는 `message`, `data` 두 필드이다. `success` 필드는 없다. 오류는 공통 `ProblemDetail` 형식이며 `code`로 오류를 식별한다. 인증 오류는 SecurityErrorHandler가 별도로 생성한다.
- 모든 JSON 예시는 설명용이며 실제 서버 호출 결과가 아니다.

### 공통 오류

| HTTP | 코드 | 조건 |
|---:|---|---|
| 400 | INVALID_INPUT_VALUE | 잘못된 ID, 요청 구조, 필드, 값, 파일 |
| 401 | UNAUTHORIZED | principal 누락 또는 회원 없음 |
| 401 | INVALID_TOKEN | 유효하지 않은 JWT 또는 principal이 양의 long으로 변환 불가 |
| 401 | EXPIRED_TOKEN | JWT 유효기간 만료 |
| 403 | ACCESS_DENIED | 비활성 회원 또는 ADMIN 아님 |
| 404 | RESOURCE_NOT_FOUND | 카페 없음/비활성, 이미지 없음 |
| 409 | RESOURCE_CONFLICT | 이미지 순서 중복 또는 최대 개수 초과 |
| 400 | INVALID_REQUEST_BODY | JSON 본문 파싱 실패 |
| 413 | FILE_SIZE_EXCEEDED | multipart 허용 크기 초과 (공통 핸들러) |
| 500 | INTERNAL_SERVER_ERROR | 데이터 접근 오류 및 명시적으로 처리된 저장 실패 등 |

HTTP 매핑은 ErrorCode, GlobalExceptionHandler, SecurityErrorHandler 원문 기준이다. Bean Validation 오류에는 `errors`가 추가될 수 있다. Enum 바인딩, 필수 multipart 누락 등 Spring MVC 기본 오류는 원래 HTTP 상태를 유지하며 모든 오류에 `code`가 보장되는 것은 아니다. 아래 예시는 설명용이며 모든 오류 조합의 실제 HTTP 응답을 재현한 것은 아니다.

```json
{
  "type": "about:blank",
  "title": "Not Found",
  "status": 404,
  "detail": "카페를 찾을 수 없습니다.",
  "instance": "/api/admin/cafes/168",
  "code": "RESOURCE_NOT_FOUND"
}
```

## 3. 상세 API

### AC-01. 카페 현황 집계

`GET /api/admin/cafes/summary`

- Path / Query / Body: 없음.
- ACTIVE 카페 전체 및 등록 상태별 개수 집계. 목록 필터와 독립적이다.
- 응답: `totalCount`, `completedCount`, `pendingCount`, `needsUpdateCount` (long).
- 오류: 공통 인증·권한·서버 오류.

**200 응답 예시**

```json
{
  "data": {
    "totalCount": 6,
    "completedCount": 0,
    "pendingCount": 3,
    "needsUpdateCount": 3
  },
  "message": "요청이 성공적으로 처리되었습니다."
}
```

### AC-02. 카페 목록 조회

`GET /api/admin/cafes?q=카페&region=성동구&page=0&size=10`

Path / Body: 없음.

| Query | 타입 | 필수 | 기본값 | 검증 및 설명 |
|---|---|---|---|---|
| q | string | N | 빈 문자열 | 최대 200자, 카페명·지번·도로명 부분 검색 |
| region | string | N | 빈 문자열 | 최대 100자, 서울 자치구 정확 일치 |
| registrationStatus | enum | N | 전체 | COMPLETED, PENDING, NEEDS_UPDATE |
| sort | enum | N | CREATED_DESC | CREATED_DESC, CREATED_ASC, UPDATED_DESC, NAME_ASC |
| page | integer | N | 0 | 0 이상, 0-based |
| size | integer | N | 10 | 1~100 |

- ACTIVE만 조회. q/region 앞뒤 공백 제거. 검색은 대소문자 무시, LIKE 특수문자 이스케이프.
- 지역은 저장된 `c.sigungu`를 `region`으로 반환한다. 필터는 `c.sido = '서울특별시' AND c.sigungu = :region`을 사용한다. 서울 25개 자치구를 지원하며 지역 미확정 카페도 지역 필터 미지정 시 조회된다. `sido`, `sigungu`, `sigunguCode`는 nullable 문자열이다.
- 총 개수와 목록은 REPEATABLE_READ 읽기 트랜잭션. `totalPages=ceil(totalElements/size)`; 결과 0건이면 0페이지. `hasNext = page + 1 < totalPages`.
- 정렬 동률: 등록 최신/수정 최신은 cafe_id DESC, 등록 오래된순/이름순은 cafe_id ASC.
- 오류: 공통 오류 및 잘못된 Query (400 예상).

**200 응답 예시**

```json
{
  "data": {
    "items": [
      {
        "cafeId": "168",
        "name": "테스트 카페",
        "address": null,
        "roadAddress": "서울특별시 성동구 살곶이길 230",
        "region": "성동구",
        "sido": "서울특별시",
        "sigungu": "성동구",
        "sigunguCode": null,
        "businessHours": {
          "mon": "09:00-22:00",
          "sun": "CLOSED"
        },
        "seatCount": 20,
        "registrationStatus": "PENDING",
        "createdAt": "2026-12-11T02:00:00Z",
        "updatedAt": "2026-12-11T02:00:00Z"
      }
    ],
    "page": 0,
    "size": 10,
    "totalElements": 1,
    "totalPages": 1,
    "hasNext": false
  },
  "message": "요청이 성공적으로 처리되었습니다."
}
```

응답 필드: `items` 배열, `page`/`size` int, `totalElements`/`totalPages` long, `hasNext` boolean. Item의 `cafeId`는 string, 이름·주소·region·sido·sigungu·sigunguCode는 string (선택 정보 null 가능), businessHours는 JSON 객체 또는 null, seatCount는 integer 또는 null, registrationStatus는 enum, createdAt/updatedAt은 Instant.

### AC-03. 카페 상세 조회

`GET /api/admin/cafes/{cafeId}`

- Path: cafeId (필수, 양의 long). Query / Body 없음.
- ACTIVE 카페 기본·공간·이미지 정보 조회. 공간 정보 행이 없으면 `spaceInfo=null`, 좌표가 없는 기존 카페는 `location=null`, 이미지 없음은 `images=[]`.
- 이미지 정렬: sortOrder ASC, imageId ASC.
- 오류: 공통 오류, 유효하지 않은 ID, 미존재/비활성 카페 (404 예상).

**200 응답 예시**

```json
{
  "data": {
    "cafeId": "168",
    "name": "테스트 카페",
    "phoneNumber": "02-1234-5678",
    "address": null,
    "roadAddress": "서울특별시 성동구 살곶이길 230",
    "detailAddress": null,
    "region": "성동구",
    "sido": "서울특별시",
    "sigungu": "성동구",
    "sigunguCode": null,
    "location": {
      "lat": 37.561,
      "lng": 127.037
    },
    "status": "ACTIVE",
    "registrationStatus": "PENDING",
    "spaceInfo": {
      "businessHours": {
        "mon": "09:00-22:00",
        "sun": "CLOSED"
      },
      "seatType": null,
      "seatCount": 20,
      "seatComposition": {
        "singleSeatCount": 4,
        "doubleSeatCount": 6,
        "fourSeatCount": 8,
        "groupSeatCount": 2
      },
      "outletType": "PARTIAL",
      "outletAvailable": true,
      "wifiType": "OPEN",
      "wifiAvailable": true,
      "noiseLevel": "QUIET",
      "visitPurposes": [
        "STUDY",
        "WORK"
      ]
    },
    "images": [
      {
        "imageId": "154",
        "imageUrl": "/uploads/cafes/168/12345678-1234-1234-1234-123456789abc.jpg",
        "imageType": "MAIN",
        "originalFilename": "cafe.jpg",
        "sortOrder": 0
      }
    ],
    "createdAt": "2026-12-11T02:00:00Z",
    "updatedAt": "2026-12-11T02:00:00Z"
  },
  "message": "요청이 성공적으로 처리되었습니다."
}
```

응답 필드: 기본 필드는 위 예시와 동일. `location`은 lat/lng double, `spaceInfo`는 아래 등록 DTO와 같은 공간 필드 외에 `outletAvailable`, `wifiAvailable` (nullable boolean)을 제공한다. `images` 각 항목은 imageId(string), imageUrl(string), imageType(string), originalFilename(string), sortOrder(integer). 상세 이미지 DTO에는 cafeId 및 createdAt이 없다.

### AC-04. 카페 등록

`POST /api/admin/cafes`

Path / Query 없음. JSON 객체 필수.

| 필드 | 타입 | 필수 | 규칙 |
|---|---|---|---|
| name | string | Y | 공백 불가, 최대 200자 |
| phoneNumber | string/null | N | 전화번호 패턴 검증 |
| address | string/null | 조건부 | 지번 주소 |
| roadAddress | string/null | 조건부 | 도로명 주소; address와 둘 중 하나 이상 필수 |
| detailAddress | string/null | N | 상세 주소 |
| location | object | Y | lat/lng 필수 |
| location.lat | number | Y | 유한값, -90~90 |
| location.lng | number | Y | 유한값, -180~180 |
| spaceInfo | object/null | N | 생략/null이면 공간 정보 행 미생성 |

문자열 앞뒤 공백 제거, 빈 문자열은 null로 정규화. 전화번호는 `^(?:\\+82[- ]?)?0?\\d{1,3}[- ]?\\d{3,4}[- ]?\\d{4}$` 패턴을 사용한다. 주소·전화번호 최대 길이는 Validator에서 별도 제한하지 않으므로 DB 컬럼 제한과의 정합성 확인 필요.

#### spaceInfo 필드 (등록·수정 공통)

| 필드 | 타입 | 필수 | 허용값/제약 |
|---|---|---|---|
| businessHours | object/null | N | mon,tue,wed,thu,fri,sat,sun; HH:mm-HH:mm 또는 CLOSED |
| seatType | string/null | N | 최대 100자 |
| seatCount | integer/null | N | 0~2147483647 |
| seatComposition | object/null | N | 아래 네 필드 |
| seatComposition.singleSeatCount | integer/null | N | 0 이상, int 범위 |
| seatComposition.doubleSeatCount | integer/null | N | 동일 |
| seatComposition.fourSeatCount | integer/null | N | 동일 |
| seatComposition.groupSeatCount | integer/null | N | 동일 |
| outletType | enum/null | N | ALL, PARTIAL, NONE |
| wifiType | enum/null | N | OPEN, PASSWORD_REQUIRED, NONE |
| noiseLevel | enum/null | N | QUIET, NORMAL, LOUD |
| visitPurposes | enum array/null | N | STUDY, WORK, CONVERSATION, REST |

- 영업시간은 시작/종료 동일 불가, 종료가 시작보다 이르면 익일 종료 허용. 등록 시 개별 요일 null 불가 (미확인 요일은 생략).
- 좌석 합계는 int 최대값 이내. 전체 좌석 수가 있을 때 일부 구성 합계는 전체 이하, 네 구성 모두 입력했으면 합계와 전체가 일치해야 한다. 전체 미등록이면 구성만 입력 가능. 합계 계산 시 별도 인원 가중치 곱하지 않는다.
- 방문 목적은 null(미등록), [](명시적 해당 없음), 값 배열을 구분한다. 배열 내 null 불가, 중복 제거 및 최초 순서 유지.
- outletAvailable/wifiAvailable은 서버 계산값: NONE=false, 기타 허용 타입=true, null=null. 직접 요청 불가.
- region, sido, sigungu, sigunguCode, status, registrationStatus, images, cafeId 등 허용 목록 외 필드는 거절.
- 기본 등록 상태 ACTIVE/PENDING, PostGIS SRID 4326, 생성·수정 시각 설정, 감사 로그 CREATE 기록. 이미지 업로드는 별도 API.
- 오류: 공통 오류, JSON 구조/필수/타입/복합 규칙 위반.

**요청 예시**

```json
{
  "name": "테스트 카페",
  "phoneNumber": "02-1234-5678",
  "address": null,
  "roadAddress": "서울특별시 성동구 살곶이길 230",
  "detailAddress": null,
  "location": {
    "lat": 37.561,
    "lng": 127.037
  },
  "spaceInfo": {
    "businessHours": {
      "mon": "09:00-22:00",
      "sun": "CLOSED"
    },
    "seatType": null,
    "seatCount": 20,
    "seatComposition": {
      "singleSeatCount": 4,
      "doubleSeatCount": 6,
      "fourSeatCount": 8,
      "groupSeatCount": 2
    },
    "outletType": "PARTIAL",
    "wifiType": "OPEN",
    "noiseLevel": "QUIET",
    "visitPurposes": [
      "STUDY",
      "WORK"
    ]
  }
}
```

**201 응답 예시**

```json
{
  "data": {
    "cafeId": "168"
  },
  "message": "요청이 성공적으로 처리되었습니다."
}
```

### AC-05. 카페 정보 수정

`PATCH /api/admin/cafes/{cafeId}`

- Path: cafeId 필수. Query 없음. JSON 객체 필수, 최상위 빈 객체 `{}`는 거절.
- 변경 가능한 필드와 자료형은 AC-04와 동일. 미전송 필드는 보존. 병합한 최종 전체 데이터에 등록과 동일한 검증을 적용한다.
- name, location 전체, lat/lng, spaceInfo 전체의 명시적 null은 불가. 기존 필수 정보 누락 시 함께 보완해야 한다.
- location 및 seatComposition 하위 필드는 개별 병합. seatComposition 전체 null은 구성 초기화.
- businessHours 전체 null은 초기화, 개별 요일 null은 제거. 병합 결과 빈 영업시간은 null.
- visitPurposes 배열은 전체 교체; null 초기화, [] 명시적 없음.
- outletType/wifiType 생략 시 기존 상세 타입 및 Boolean을 보존, 명시적 null은 둘 다 초기화.
- 기본 정보 updated_at 갱신. spaceInfo가 비어 있지 않은 객체로 요청된 경우에만 공간 정보 upsert 및 updated_by/updated_at 갱신.
- 등록 상태, 생성일, 외부 장소 ID, 카페 활성 상태는 PATCH로 변경하지 않는다.
- 관리자 행 → 활성 카페 행 순서 잠금, UPDATE 감사 로그 기록.
- 오류: 공통 오류, 검증 실패, 미존재/비활성 카페.

**요청 예시**

```json
{
  "phoneNumber": null,
  "spaceInfo": {
    "businessHours": {"mon": "10:00-22:00", "sun": null},
    "outletType": null,
    "visitPurposes": []
  }
}
```

**200 응답 예시**

```json
{
  "data": {
    "cafeId": "168"
  },
  "message": "요청이 성공적으로 처리되었습니다."
}
```

### AC-06. 카페 삭제

`DELETE /api/admin/cafes/{cafeId}`

- Path: cafeId 필수. Query / Body 없음.
- Soft Delete: ACTIVE → INACTIVE, updated_at 갱신. 카페 및 연관 DB 데이터와 이미지 파일 유지. DEACTIVATE 감사 로그.
- 비활성 카페는 관리자 목록·집계·상세 및 이미지 파일 조회에서 제외. 이미 비활성인 카페를 다시 삭제하면 RESOURCE_NOT_FOUND.
- 일반 사용자 검색과 비교 조회·비교 대상 목록에서 제외되고 신규 비교 등록은 거부된다(실제 통합 검증 완료). 기존 비교 행은 보존되며 후속 성공한 추가/개별 삭제 또는 전체 초기화에서 정리될 수 있다. 상세 조회·즐겨찾기 및 기타 타 담당 기능은 별도 확인 대상이다.

**200 응답**

```json
{
  "data": null,
  "message": "요청이 성공적으로 처리되었습니다."
}
```

### AC-07. 이미지 등록

`POST /api/admin/cafes/{cafeId}/images`

Path: cafeId 필수. Query 없음. multipart/form-data.

| Part | 타입 | 필수 | 규칙 |
|---|---|---|---|
| file | binary | Y | JPG/JPEG/PNG/WEBP, 기본 최대 5MB (설정값) |
| imageType | enum | Y | MAIN, ADDITIONAL |
| sortOrder | integer | Y | MAIN=0; ADDITIONAL=1~4 |

- 카페당 최대 5장, 동일 sortOrder 중복 금지. 대표 1장 및 추가 최대 4장. 대표 이미지 존재가 추가 이미지 등록의 필수 조건은 아니다.
- 확장자, MIME, 파일 헤더 시그니처 일치 검증 (전체 이미지 디코딩 검사와는 다름). 빈 파일 불가. 원본 파일명 최대 255자, 경로 구분자·콜론·제어문자 금지.
- 저장 경로 기본 `uploads/cafes/{cafeId}/{UUID}.{ext}`; jpeg 확장자는 jpg로 정규화.
- 메타데이터 등록, 카페 updated_at 갱신, UPDATE 감사 로그 (이미지 등록).
- 오류: 공통 오류, 파일/순서 오류, 카페 미존재, 순서 중복/5장 초과 RESOURCE_CONFLICT.

**multipart 예시 (Postman Body → form-data)**

| Key | Type | Value |
|---|---|---|
| file | File | cafe.jpg |
| imageType | Text | MAIN |
| sortOrder | Text | 0 |

**201 응답 예시**

```json
{
  "data": {
    "imageId": "154",
    "imageUrl": "/uploads/cafes/168/12345678-1234-1234-1234-123456789abc.jpg",
    "imageType": "MAIN",
    "originalFilename": "cafe.jpg",
    "sortOrder": 0,
    "cafeId": "168",
    "createdAt": "2026-12-11T02:00:00Z"
  },
  "message": "요청이 성공적으로 처리되었습니다."
}
```

### AC-08. 이미지 교체

`PUT /api/admin/cafes/{cafeId}/images/{imageId}`

- Path: cafeId, imageId 필수. Query 없음.
- multipart/form-data: `file`(binary, 필수)만 전송. 파일 검증은 AC-07과 동일.
- 해당 활성 카페 소속 이미지 존재 필요. imageId, cafeId, imageType, sortOrder, createdAt 유지. imageUrl 및 originalFilename 변경.
- 새 파일 저장 후 메타데이터 교체. DB commit 이후 기존 파일 정리. updated_at 갱신 및 UPDATE 감사 로그 (이미지 교체).
- 오류: 공통 오류, 파일 검증 실패, 미존재 카페/이미지.

**200 응답 예시**

```json
{
  "data": {
    "imageId": "154",
    "imageUrl": "/uploads/cafes/168/87654321-1234-1234-1234-123456789abc.png",
    "imageType": "MAIN",
    "originalFilename": "new.png",
    "sortOrder": 0,
    "cafeId": "168",
    "createdAt": "2026-12-11T02:00:00Z"
  },
  "message": "요청이 성공적으로 처리되었습니다."
}
```

### AC-09. 이미지 삭제

`DELETE /api/admin/cafes/{cafeId}/images/{imageId}`

- Path: cafeId, imageId 필수. Query / Body 없음.
- 활성 카페 소속 이미지 메타데이터 물리 삭제. DB commit 이후 파일 삭제. 남은 이미지 sortOrder는 재정렬하지 않는다.
- 카페 updated_at 갱신, UPDATE 감사 로그 (이미지 삭제). 카페 자체 Soft Delete와 구분.
- 오류: 공통 오류, 미존재/비활성 카페, 미존재/다른 카페 이미지.

**200 응답**

```json
{
  "data": null,
  "message": "요청이 성공적으로 처리되었습니다."
}
```

### AC-10. 이미지 파일 조회

`GET /uploads/cafes/{cafeId}/{filename}`

- URL prefix는 `app.cafe-image.url-prefix` 설정으로 변경 가능 (기본 `/uploads/cafes`).
- Path: 양의 cafeId, 소문자 UUID 형태 파일명 + jpg/png/webp 확장자 필수.
- Query / Body 없음. 활성 카페 및 해당 URL 메타데이터 존재 확인 후 실제 파일 반환.
- 성공: HTTP 200, binary Resource (JSON envelope 없음); Content-Type image/jpeg, image/png 또는 image/webp; Cache-Control: no-store; X-Content-Type-Options: nosniff.
- 잘못된 ID/파일명, 비활성·삭제 이미지 및 파일 없음: RESOURCE_NOT_FOUND. 파일 I/O 오류는 저장소 오류 처리에 따름.
- SecurityConfig에서 해당 prefix의 GET `/*/*`를 permitAll로 설정한다. 비활성 이미지의 공개 접근 차단 및 파일 보존은 실제 통합 스크립트에서 확인했다.

## 4. 공통 데이터 및 트랜잭션 정책

| 구분 | 정책 |
|---|---|
| 카페 활성 상태 | ACTIVE / INACTIVE |
| 정보 등록 상태 | COMPLETED / PENDING / NEEDS_UPDATE (활성 상태와 별개) |
| 쓰기 잠금 | 관리자 회원 FOR UPDATE → 활성 카페 FOR UPDATE; 등록은 관리자 행 잠금 후 신규 행 삽입 |
| 감사 로그 | AdminCafeAuditRepository가 스냅샷 JSON을 Map으로 변환하여 공통 AuditLogService.record(MANDATORY)에 위임; target_type=CAFE, before/after JSONB, admin_id, target_id, action, changed_at(DB 기본값) 기록 |
| 로그 Action | CREATE, UPDATE, DEACTIVATE (이미지 등록·교체·삭제는 UPDATE) |
| DB 변경 | 감사 로그와 동일 트랜잭션, 로그 실패 시 DB 변경 롤백 |
| 파일 보상 | 신규 파일은 rollback 확정 시 정리; 교체·삭제의 기존 파일은 commit 이후 정리 |
| 파일 정리 실패 | 로그 기록, 이미 확정된 DB 결과는 변경하지 않음; 결과 불명확 시 정합성 확인 필요 |
| FE 저장 | 카페 등록/수정과 이미지 작업은 별도 API 요청; 전체 작업에 단일 DB 트랜잭션 보장 없음 |

### 4.1 지역 정보 및 Migration 정책

- `V4__extend_admin_cafe_management.sql`: 기존 카페의 등록 상태는 NEEDS_UPDATE, 신규 카페 기본값은 PENDING. 공간 정보 및 이미지 제약조건과 인덱스 포함.
- `sido` VARCHAR(30), `sigungu` VARCHAR(50), `sigungu_code` VARCHAR(10). 응답의 `region`은 `sigungu`와 동일한 하위 호환 필드이다.
- 서울/서울시/서울특별시 표기를 서울특별시로 정규화. 서울 25개 자치구만 확정 저장한다. 도로명 우선, 미확정이면 지번 보조. 단 도로명이 명확한 서울 외 지역이면 서울 지번으로 덮어쓰지 않는다.
- 자치구 확인 실패 또는 서울 외 지역은 신규 지역 필드 NULL. 주소·좌표·admin_dong_code·commercial_area_code 보존.
- Backfill은 ACTIVE/INACTIVE 모두 대상. INSERT 및 실제 address/road_address 변경 시 `trg_cafes_sync_region`이 지역 재계산 및 sigungu_code 초기화. 주소 값이 동일한 UPDATE는 그대로 반환한다.
- `sigungu_code`는 검증된 코드 데이터 확보 전까지 활용하지 않는다. 부분 복합 인덱스 `idx_cafes_admin_region` (sido, sigungu), 조건 status='ACTIVE'.
- POST/PATCH는 지역 필드를 직접 받지 않는다. FE 주소 기반 미리보기는 참고값이며 DB 저장 결과가 기준이다.
- 비교 관리 담당자와 회원 → 카페 순서 합의: 비교 목록 변경은 회원 FOR UPDATE 후 관련 카페 cafe_id 오름차순 FOR SHARE. 관리자 변경은 단일 카페 FOR UPDATE. 실제 비교 PUT 및 관리자 DELETE 동시 HTTP 요청 5회에서 최종 목록 정합성을 확인했다. DB 잠금 경합 순서를 강제한 검증은 아니다.

- V4 지역 함수 4개는 `public`에 고정하지 않고 Flyway 적용 스키마에 생성한다. 다른 지역 함수를 호출하는 파생 함수와 트리거 함수는 `SET search_path FROM CURRENT`로 생성 시점 경로를 보존한다. 기존 적용본의 체크섬을 임의로 수정하지 않는다.

### 4.2 공통 감사 로그 및 FE 접근 제어

- 카페 등록 CREATE(before=null), 수정 UPDATE, 비활성화 DEACTIVATE, 이미지 변경 UPDATE. 대상 CAFE. 기존 감사 로그 데이터는 변경하지 않는다.
- 스냅샷은 cafe(좌표 lat/lng 포함), spaceInfo, images(정렬된 배열)를 포함한다. 비활성화 후에도 스냅샷 조회가 가능하다. 이미지 작업의 세부 구분은 before/after 차이로 확인한다.
- `AuditLogService.record` 및 관리자 스냅샷/기록 메서드는 기존 쓰기 트랜잭션에 참여한다. 예외 발생 시 롤백하는 구조이며 관리자 서비스 DB 테스트를 실행하여 통과했다. 모든 장애 상황에 대한 보장을 의미하지는 않는다.
- `/admin/login`은 별도 로그인 경로. `/admin/spaces`, `/admin/spaces/new`, `/admin/spaces/:cafeId`, `/admin/spaces/:cafeId/edit`는 공통 `AdminRoute` 및 `AdminLayout` 하위에 배치한다. `/admin`은 spaces로 이동한다.
- `AdminRoute`는 저장 세션의 ADMIN 역할을 확인하고 불충족 시 `/admin/login`으로 이동한다. 개발 인증 Mock 모드에서는 통과한다. 토큰 만료나 서버 계정 상태 사전 확인은 수행하지 않으며 실제 권한 검증은 백엔드가 담당한다.
- FE API 클라이언트는 Bearer 토큰을 요청에 첨부한다. 현재 공통 응답 인터셉터에 자동 로그아웃 기능은 없다. 관리자 오류 처리 유틸리티에서 401/403/404/409/413 메시지를 처리한다.
- 이미지 크기 기본 설정: 파일 5MB, multipart 요청 전체 6MB. 각각 `CAFE_IMAGE_MAX_FILE_SIZE`, `CAFE_IMAGE_MAX_REQUEST_SIZE`로 설정한다. 전체 이미지 디코딩 및 해상도 제한은 미구현이다.

## 5. 미확정 및 후속 작업

- 감사 로그 조회: `GET /api/admin/cafes/{cafeId}/histories` 미구현. 공통 모듈은 쓰기 기록을 제공한다.
- 등록 상태 직접 변경 API 미구현. 자동 상태 전환 규칙을 임의로 추가하지 않는다. 최초 요구사항 충족 여부는 별도 확인 대상이다.
- 이미지 전체 디코딩/해상도 제한, 파일 정리 실패 자동 재시도/고아 파일 청소, 공통 토큰 만료 자동 로그아웃은 후속 개선 사항이다.
- 주현님 V3는 dev에 반영됐다. 연승님 카페 상세 ACTIVE 조건 및 즐겨찾기 정합성 수정은 dev 미반영으로 병합 전 협의가 필요하다. 공유 DB에 수정 전 V4가 적용됐는지도 확인해야 한다.

### 5.1 검증 이력

2026-12-12 로컬 실행 로그 기준. 서로 다른 단계와 전용 DB에서 실행한 누적 결과이다.

| 구분 | 결과 |
|---|---|
| 일반 JUnit | 615건, 실패·오류·skip 0 |
| 관리자 카페 및 이미지 DB JUnit | 67건, 실패·오류·skip 0 |
| 검색·비교·비교 대상·현장 인증 DB JUnit | 33건, 실패·오류·skip 0 |
| 수정 V4 Flyway | 새 DB V1~V4 적용 및 재기동 검증 성공 |
| Backend bootJar | 성공 |
| Frontend lint/build | 경고·오류 0, 빌드 성공 |
| 실제 관리자 UI | 로그인·등록·조회·검색·필터·수정·이미지 교체/삭제·새로고침 확인 |
| 실제 API/DB 스크립트 | 71개 검사 통과, 실패 0 (동시 요청 5회 포함) |

비교 등록과 삭제 동시 요청은 PUT 200/DELETE 200 네 회, PUT 404/DELETE 200 한 회였다. 다섯 회 모두 비활성 카페가 최종 비교 목록에서 제외됐다. 715개 JUnit과 71개 스크립트 검사 항목은 구분한다. 마지막 공백 정리 후 전체 `build` 재실행은 PR 제출 전 확인 대상으로 남아 있다.

## 6. 구현 근거

- API 매핑: AdminCafeController, AdminCafeImageController, CafeImageController.
- 요청/응답: AdminCafeCreateRequest, AdminCafeUpdateRequest, AdminCafeListQuery, AdminCafeListResponse, AdminCafeDetailResponse, AdminCafeSaveResponse, AdminCafeSummaryResponse, AdminCafeImageResponse.
- 검증: AdminCafeCreateValidator, AdminCafePatchValidator, AdminCafeValidator, AdminCafeImageValidator, AdminCafeAccessValidator, AdminCafeWriteAccessValidator.
- 저장/병합: AdminCafeService, AdminCafePatchMerger, AdminCafeRepository, AdminCafeImageService, AdminCafeImageRepository, AdminCafeAuditRepository, LocalCafeImageStorage, CafeImageStorageProperties.
- 공통 규격: ApiResponse, ErrorCode, GlobalExceptionHandler, SecurityConfig, SecurityErrorHandler. 공통 모듈: AuditLogService, AuditLogRepository, AuditAction, AuditTargetType, AdminRoute. FE: App.jsx, adminCafeApi.js, cafeErrorUtils.js, shared/api/client.js. DB: V4__extend_admin_cafe_management.sql.
- 이전 팀 명세서: BEENTEUM 기능별 API 명세서 (보완본), 2026-11-18 (v1.0의 참조 기록).

이 문서는 v1.1의 10개 API 구조를 유지하고 2026-12-12 로컬 통합 검증 및 V4 격리 수정을 반영한 v1.2이다. JSON 예시는 실제 호출 결과가 아니며 검증 결과는 제공된 로컬 실행 로그에 근거한다.
