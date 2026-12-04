# BEENTEUM 인증 / 권한 가이드 (Backend)

JWT 인증, USER / ADMIN 권한, 비회원 접근 규칙을 정리한다.
코드 위치: `backend/src/main/java/com/beentteum/common/security/`

---

## 1. 사용자 유형과 권한

| 사용자 | 토큰 | Spring Security 권한 | 접근 가능 |
|--------|------|------|-----------|
| 비회원 | 없음 | - | 공개 경로만 |
| 회원 | JWT (`role: USER`) | `ROLE_USER` | 공개 경로 + 인증 경로 |
| 관리자 | JWT (`role: ADMIN`) | `ROLE_ADMIN` | 공개 경로 + 인증 경로 + `/api/admin/**` |

- 회원 로그인과 관리자 로그인은 같은 JWT 구조를 사용한다. 관리자 로그인 API 는 DB 의 `ADMIN` 권한을 확인하고 USER 계정은 거부한다.
- User PK 는 `users.user_id`의 BIGINT이며 JWT subject 에 문자열로 저장한다.

## 2. 경로별 접근 규칙

`SecurityConfig` 에서 위에서부터 순서대로 매칭한다.

| 경로 | 접근 | 설정 위치 |
|------|------|-----------|
| `POST /api/auth/signup`, `POST /api/auth/login`, `POST /api/auth/admin/login` | 누구나 | `PUBLIC_ENDPOINTS` |
| `GET /api/auth/email-availability`, `GET /api/auth/nickname-availability` | 누구나 | `PUBLIC_ENDPOINTS` |
| `GET /api/auth/me` | 로그인 사용자 | `anyRequest().authenticated()` |
| `/error` | 누구나 | `PUBLIC_ENDPOINTS` |
| `/api/admin/**` | `ADMIN` 만 | `ADMIN_ENDPOINTS` |
| 그 외 모든 경로 | 로그인 사용자 (`USER`, `ADMIN`) | `anyRequest().authenticated()` |

## 3. 인증 API

성공 응답은 `ApiResponse`의 `{ "message": "...", "data": ... }` 구조를 사용한다. 오류는 기존 `ProblemDetail`과 `code`를 사용한다.

| Method / Path | Request | 성공 |
|---|---|---|
| `POST /api/auth/signup` | `{email,password,nickname,phoneNumber,consents:[{code,version,accepted}]}` | 201, 사용자 정보. 비밀번호 확인값은 보내지 않는다. |
| `POST /api/auth/login` | `{email,password}` | 200, `{accessToken,tokenType,expiresIn,user}` |
| `POST /api/auth/admin/login` | `{email,password}` | 200, 관리자 JWT. USER 계정은 403 |
| `GET /api/auth/me` | `Authorization: Bearer <JWT>` | 200, 비밀번호를 제외한 사용자 정보 |
| `GET /api/auth/email-availability?email=...` | 이메일 query | 200, `{available:boolean}` |
| `GET /api/auth/nickname-availability?nickname=...` | 닉네임 query | 200, `{available:boolean}` |

- 가입 시 이메일/닉네임 중복을 다시 검증하고 BCrypt 해시, USER 권한, ACTIVE 상태로 저장한다.
- 약관 버전은 현재 `1.0`이다. 필수 약관(`age`, `service`, `privacy`, `location`) 동의를 서버에서도 확인하며 선택 여부와 동의 시각도 저장한다.
- 전화번호는 정규화해 저장하지만 휴대폰 인증이 완료된 것으로 표시하지 않는다. `phone_verified_at`은 NULL이다.
- `users`의 profile columns와 `user_terms_consents`는 `V2__add_auth_profile_and_consents.sql`에서 추가한다. 기존 행은 닉네임/전화번호가 NULL인 상태로 유지된다.
- 이메일/비밀번호 오류는 동일한 401 응답을 사용한다. 중복은 409, 입력/동의 검증 실패는 400, 비활성 계정 또는 관리자 권한 부족은 403이다.

### 비회원 조회 API (확정 필요)

기획상 비회원도 HOME, 공간 탐색, 카페 상세, 카페 비교를 볼 수 있다.
그런데 현재 규칙에서는 `/api/auth/**` 외 모든 경로가 로그인을 요구한다.

카페 조회 API 경로가 API 규격 문서에서 확정되면, 비회원 조회용 경로를 `PUBLIC_ENDPOINTS` 에 추가한다.

```java
// 예시: 조회(GET)만 공개하는 경우 - HttpMethod 를 지정해 등록/수정/삭제는 계속 보호
.requestMatchers(HttpMethod.GET, "/api/cafes/**").permitAll()
```

- 공개 경로에서도 토큰이 있으면 JWT 필터가 인증 정보를 넣는다. 그래서 같은 API 안에서 "로그인 사용자면 즐겨찾기 여부 표시" 같은 분기가 가능하다 (`@AuthenticationPrincipal String userId` 가 비회원이면 `null`).
- 제보, 즐겨찾기, QR 인증, 마이페이지는 회원 전용이므로 공개 경로에 넣지 않는다.

## 4. JWT 인증 흐름

```text
요청 ─▶ JwtAuthenticationFilter ─▶ AuthorizationFilter(경로 권한 검사) ─▶ Controller
          │ Authorization: Bearer {token} 추출
          │ JwtTokenProvider.getAuthentication(token)
          │   - 서명 검증, 만료(exp) 검증
          │   - 성공: SecurityContext 에 인증 저장 (principal = userId, 권한 = ROLE_USER/ROLE_ADMIN)
          │   - 실패: 인증 없이 통과 → 보호된 경로면 401
```

| 클래스 | 역할 |
|--------|------|
| `JwtTokenProvider` | 토큰 생성(`createAccessToken`), 검증 + Authentication 변환(`getAuthentication`) |
| `JwtAuthenticationFilter` | Bearer 토큰 추출 및 SecurityContext 설정 |
| `SecurityConfig` | 공개/인증/ADMIN 경로 규칙, Stateless, CORS, 필터 등록 |
| `JwtProperties` | `jwt.secret`, `jwt.access-token-expiration` 바인딩 |
| `Role` | `USER`, `ADMIN` |

토큰 Payload:

```json
{ "sub": "<userId>", "role": "USER", "iat": 1700000000, "exp": 1700001800 }
```

- 서명: HMAC-SHA (키 길이에 따라 HS256~HS512). 키는 환경변수 `JWT_SECRET` (Base64, 32byte 이상)
- 유효기간: `JWT_ACCESS_TOKEN_EXPIRATION` (기본 30m)
- 검증 시 DB 를 조회하지 않는다(Stateless). 탈퇴/정지 사용자 즉시 차단이 필요하면 추후 검토.
- Refresh Token 은 아직 없다. 필요하면 auth 기능 개발 시 추가한다.

## 5. Authorization Header 사용법

```http
GET /api/favorites HTTP/1.1
Authorization: Bearer eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiI0MiIs...
```

- 형식: `Bearer` + 공백 1칸 + 토큰
- 응답 코드
  - 토큰 없음 / 위조 / 만료 / 형식 오류 → `401 Unauthorized`
  - 인증됐지만 권한 부족 (USER 가 `/api/admin/**`) → `403 Forbidden`
- 401/403 응답 Body 는 공통 오류 규격(`application/problem+json`)이다.

| 상황 | HTTP | `code` |
|------|------|--------|
| 토큰 없음 / `Bearer` 형식 아님 | 401 | `UNAUTHORIZED` |
| 토큰 만료 | 401 | `EXPIRED_TOKEN` |
| 위조 / 형식 오류 토큰 | 401 | `INVALID_TOKEN` |
| 권한 부족 (USER 가 `/api/admin/**`) | 403 | `ACCESS_DENIED` |

```json
{ "title": "Unauthorized", "status": 401, "detail": "만료된 토큰입니다.", "instance": "/api/favorites", "code": "EXPIRED_TOKEN" }
```

- Frontend 는 `EXPIRED_TOKEN` 이면 재로그인, `ACCESS_DENIED` 면 권한 안내를 하면 된다.
- 공개 경로에서는 만료·위조 토큰을 보내도 오류 없이 비회원처럼 처리한다.
- 구현: `SecurityErrorHandler`(응답 작성), `JwtAuthenticationFilter`(실패 원인 전달)

Frontend 는 로그인 성공 후 access token과 안전한 사용자 요약을 `sessionStorage`에 저장하고 Axios 요청마다 `Authorization: Bearer` 헤더를 추가한다. 탭을 닫으면 세션이 제거된다.

```js
apiClient.get('/api/favorites');
```

## 6. Backend 에서 로그인 사용자 사용하기

```java
@GetMapping("/api/favorites")
public List<FavoriteResponse> myFavorites(@AuthenticationPrincipal String userId) {
    return favoriteService.findByUser(userId);
}
```

- JWT principal 은 문자열 user ID이며 DB 조회 시 BIGINT로 변환한다.
- 메서드 단위 권한이 필요하면 `@EnableMethodSecurity` 를 추가하고 `@PreAuthorize("hasRole('ADMIN')")` 를 사용한다 (현재 미사용).

### JWT 와 visitToken 은 다르다

| | JWT (Access Token) | visitToken (FieldAuthSession) |
|--|--|--|
| 목적 | 회원/관리자 로그인 인증 | 현장 제보 자격 (QR + GPS 100m 인증 성공) |
| 담당 패키지 | `common.security`, `auth` | `fieldauth`, `report` |
| 유효기간 | 30분 (설정) | 15분 |
| 사용 횟수 | 만료 전 계속 사용 | 성공 제보 1회 후 재사용 불가 |
| 저장 | 서버 저장 없음 | Redis (TTL) 예정 |

제보 API 는 JWT(회원 로그인) + visitToken 을 둘 다 확인해야 한다. visitToken 은 JWT 와 별개로 `fieldauth` 기능에서 구현한다.

## 7. 후속 인증 작업

기본 이메일 가입/로그인, 관리자 로그인, 사용자 조회 및 중복 확인을 구현했다. 다음 기능은 provider 계약 또는 별도 제품 요구사항이 확정된 뒤 진행한다.

| 작업 | 현재 상태 |
|------|-----------|
| 카카오/Google OAuth | Provider callback, 계정 연결 및 코드 교환 API 미구현 |
| 휴대폰 인증 | 번호는 미인증 상태로 저장. SMS provider 연동 없음 |
| 이메일 인증 / 비밀번호 재설정 | 미구현 |
| 가맹점 가입 / 사업자 인증 및 파일 업로드 | 미구현 |
| 회원가입 100P 지급 | 포인트 원장/API가 없어 미구현 |
| Refresh token / 자동 재인증 | 미구현. Access token 만료 후 재로그인 필요 |
| 정지 계정의 모든 보호 API 즉시 차단 | JWT 필터는 DB를 조회하지 않음. `/api/auth/me`에서만 계정 상태를 재확인 |
