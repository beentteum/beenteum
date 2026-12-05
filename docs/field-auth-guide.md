# BEENTEUM 현장 인증(QR + GPS) 가이드

담당: 문수빈 · 패키지: `com.beentteum.fieldauth` · 화면: `frontend/src/features/fieldauth`

---

## 1. 규칙

| 규칙 | 내용 |
|------|------|
| QR 확인 | `qr_codes.qr_token` 이 존재하고 QR·카페가 모두 `ACTIVE` 여야 한다 |
| GPS 인증 | 현재 위치가 카페(`cafes.location`) 반경 **100m 이내** (PostGIS `ST_Distance` geography 기준, 100m 포함) |
| 15분 인증 | 인증 성공 시 `field_auth_sessions` 에 세션 저장 → visitToken 발급. **15분 동안 유효** |
| 1회 사용 | visitToken 은 제보 1회에 사용되면 재사용 불가 (`reports.session_id` UNIQUE) |
| 60분 제한 | 같은 회원이 같은 카페에 마지막으로 제보한 지 **60분 이내면 인증 거부** |
| 재인증 | 다시 인증하면 같은 카페의 이전 미사용 세션은 `REVOKED` (동시에 유효한 세션은 1개) |
| 개인정보 | GPS 좌표는 거리 계산에만 쓰고 DB/로그에 저장하지 않는다 |

- Redis 없이 DB(`authenticated_at`, `reports.reported_at`) 시각으로 15분/60분을 판단한다. 추후 Redis 로 옮겨도 API 는 그대로다.
- visitToken 값은 `session_id` 이다. 세션의 `user_id` 와 JWT 의 userId 가 같아야만 쓸 수 있으므로 다른 회원이 사용할 수 없다.

## 2. API (회원 전용, `Authorization: Bearer <JWT>` 필요)

### POST `/api/field-auth/sessions` — QR + 위치 인증

Request

```json
{ "qrToken": "BT-1234-ABCD", "latitude": 37.5446, "longitude": 127.0557 }
```

Response `201`

```json
{
  "message": "현장 인증이 완료되었습니다.",
  "data": {
    "visitToken": "55",
    "cafeId": "10",
    "cafeName": "빈틈 카페 성수점",
    "distanceMeters": 42,
    "authenticatedAt": "2026-12-05T12:00:00Z",
    "expiresAt": "2026-12-05T12:15:00Z",
    "remainingSeconds": 900
  }
}
```

### GET `/api/field-auth/sessions/current?cafeId=10` — 아직 유효한 인증 조회

- 유효한 인증이 있으면 위와 같은 `data` (`distanceMeters` 는 null)
- 없으면 `200`, `data: null`

### 오류 (`ProblemDetail` + `code`)

| HTTP | code | 상황 | 화면 |
|------|------|------|------|
| 400 | `INVALID_INPUT_VALUE` | qrToken 누락, 위경도 범위 오류, cafeId 형식 오류 | - |
| 400 | `INVALID_QR_CODE` | 없는 QR, 비활성 QR/카페 | "QR 코드를 확인해 주세요" Modal |
| 401 | `UNAUTHORIZED` 등 | 로그인 안 함 / 토큰 만료 | "로그인이 필요해요" Modal |
| 403 | `LOCATION_OUT_OF_RANGE` | 반경 100m 밖, 카페 위치 미등록 | "카페 근처에서 인증해 주세요" Modal (detail 에 현재 거리) |
| 429 | `REPORT_COOLDOWN` | 같은 카페 60분 이내 제보 이력 | "잠시 후 다시 제보할 수 있어요" Modal (detail 에 남은 분) |
| 403 | `FIELD_AUTH_REQUIRED` | (제보 API) visitToken 없음/만료/사용됨/다른 회원·카페 | 제보 화면에서 QR 재인증 안내 |

## 3. 제보 API 에서 visitToken 검증하기 (report 담당자용)

```java
// ReportService
long sessionId = fieldAuthService.verifyVisitToken(userId, request.visitToken(), cafeId);
// reports INSERT 시 session_id = sessionId 저장 → UNIQUE 제약으로 같은 visitToken 중복 제보 불가
```

`verifyVisitToken` 은 본인 세션인지, 같은 카페인지, `ACTIVE` 이고 아직 제보에 쓰이지 않았는지, 15분이 지나지 않았는지 확인하고 아니면 `FIELD_AUTH_REQUIRED` 를 던진다.

## 4. Frontend

| 경로 | 설명 |
|------|------|
| `/qr-auth?cafeId=10` | 카페 상세 → "QR 인증" 버튼으로 진입. 앱 안 카메라 스캔 또는 코드 직접 입력 |
| `/qr-auth?token=<qrToken>` | 매장 QR 에 이 URL 을 넣으면 휴대폰 기본 카메라로 찍었을 때 바로 인증 시작 |

- 앱 안 스캔은 브라우저 내장 `BarcodeDetector` 사용 (Chrome/Android). 미지원 브라우저(iOS Safari 등)는 기본 카메라 진입 또는 직접 입력.
- 카메라/위치는 **https 또는 localhost** 에서만 동작한다. 휴대폰에서 `http://<내 IP>:5173` 로 접속하면 막힌다.
- 인증 성공 시 visitToken 을 `sessionStorage['beenteum-visit']` 에 저장한다. 제보 화면에서는 `getSavedVisit(cafeId)` 로 꺼내 쓴다.
- 성공 Modal 의 "혼잡도 제보하기" 는 `/cafes/:cafeId/report` 로 이동한다 (제보 화면 경로 확정 시 수정).
- Mock: `VITE_FIELD_AUTH_API_ENABLED=false`(기본) 이면 Mock. 코드 `MOCK-INVALID`, `MOCK-FAR`, `MOCK-COOLDOWN` 으로 오류 Modal 확인, 그 외 입력은 성공.
- 실제 API: `frontend/.env.local` 에 `VITE_AUTH_API_ENABLED=true`, `VITE_FIELD_AUTH_API_ENABLED=true` 후 실제 로그인.

## 5. 로컬 테스트 데이터

`psql beentteum` 에서 실행. 좌표는 지금 있는 곳(구글 지도에서 우클릭 → 좌표 복사)으로 바꾼다. `ST_MakePoint(경도, 위도)` 순서 주의.

```sql
INSERT INTO cafes (name, address, location, status)
VALUES ('QR 테스트 카페', '테스트 주소', ST_SetSRID(ST_MakePoint(127.0557, 37.5446), 4326), 'ACTIVE')
RETURNING cafe_id;

-- 위에서 나온 cafe_id 로 QR 등록
INSERT INTO qr_codes (cafe_id, qr_token) VALUES (<cafe_id>, 'TEST-QR-0001');
```

curl 테스트 (로그인해서 받은 accessToken 사용):

```bash
curl -X POST http://localhost:8080/api/field-auth/sessions \
  -H "Authorization: Bearer <accessToken>" -H "Content-Type: application/json" \
  -d '{"qrToken":"TEST-QR-0001","latitude":37.5446,"longitude":127.0557}'
```
