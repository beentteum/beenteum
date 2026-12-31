# 사용자 카페 검색·비교 API

두 조회는 비회원도 호출할 수 있다. 성공 응답은 HTTP 200이며 공통 `{"message":"…","data":{…}}` 형식을 사용한다. 오류는 [공통 API 가이드](COMMON_API_GUIDE.md)의 ProblemDetail 형식을 따른다.

## GET /api/cafes

| 요청 키 | 타입 및 기본값 | 제약 |
|---|---|---|
| `q` | 문자열, 기본 빈 문자열 | 앞뒤 공백 제거, 최대 200자, NUL 금지. 이름·지번·도로명 검색. `%`, `_`, `!`는 문자로 검색 |
| `wifi`, `outlet` | 선택 Boolean | 기존 가용성 값에 정확히 일치. 미상인 값은 true 또는 false에 매치되지 않음 |
| `south`, `west`, `north`, `east` | 선택 숫자 네 개 | 전부 제공 또는 전부 생략. 위도 ±90, 경도 ±180. south < north 및 west < east. 경계 포함 |
| `originLat`, `originLng` | 선택 숫자 쌍 | 위도 ±90, 경도 ±180. DISTANCE_ASC에 필수 |
| `sort` | `NAME_ASC` 기본, `DISTANCE_ASC` | 이름 또는 반올림 전 거리 오름차순. 거리 미상은 마지막, 동률은 카페 ID 오름차순 |
| `page`, `size` | 정수, 기본 0, 20 | page ≥ 0, size 1~100 |
| `sido` | 선택 문자열 | 앞뒤 공백 제거 후 정확히 `서울특별시`. 단독 사용 가능 |
| `sigungu` | 선택 문자열 | 앞뒤 공백 제거 후 서울 25개 자치구의 정확한 명칭. sido 필수 |
| `visitPurposes` | 선택 반복 키, 최대 4개 | `STUDY`, `WORK`, `CONVERSATION`, `REST`. OR. 중복·빈 값·소문자·쉼표 결합은 400 |
| `wifiType` | 선택 문자열 | `OPEN`, `PASSWORD_REQUIRED`, `NONE` |
| `outletType` | 선택 문자열 | `ALL`, `PARTIAL`, `NONE` |

신규 단일 키를 반복하거나 빈 값·미지원 값을 전달하면 `400 INVALID_INPUT_VALUE`다. 서울 자치구는 강남구, 강동구, 강북구, 강서구, 관악구, 광진구, 구로구, 금천구, 노원구, 도봉구, 동대문구, 동작구, 마포구, 서대문구, 서초구, 성동구, 성북구, 송파구, 양천구, 영등포구, 용산구, 은평구, 종로구, 중구, 중랑구다.

지역 필터는 저장된 지역 값에 정확히 일치시킨다. 미지정 시 지역 미분류 카페도 조회한다. 목적 필터를 지정하면 목적이 null이거나 빈 배열인 카페는 매치되지 않는다. 같은 필터 내 목적만 OR이며 각 필터 묶음은 AND다. Wi-Fi의 OPEN/PASSWORD_REQUIRED와 콘센트의 ALL/PARTIAL은 가용성 true, NONE은 false다. 일치하는 Boolean·상세 유형 조합은 AND로 처리하고 모순되는 조합은 400이다. 상세 유형 미상인 카페는 Boolean으로 조회할 수 있으며 상세 유형 필터에는 매치되지 않는다.

응답 `data`는 `items` 배열, 정수 `page`·`size`, Boolean `hasNext`다. ACTIVE 카페만 조회하며 등록 상태로 걸러내지 않는다. 마지막 페이지를 넘기면 빈 배열과 `hasNext:false`를 반환한다.

## GET /api/cafes/comparison

`cafeIds=205&cafeIds=101`처럼 반복 키로 양의 BIGINT ID 2~3개를 보낸다. 숫자값 기준 중복을 금지한다. 출발 좌표는 생략하거나 위·경도 각 한 값(유한한 숫자, 위도 ±90, 경도 ±180)을 함께 보낸다. 입력 오류는 `400 INVALID_INPUT_VALUE`, 하나라도 없거나 INACTIVE이면 `404 RESOURCE_NOT_FOUND`다. `data.items`는 요청한 ID 순서다. 저장된 비교 목록과 독립적인 조회다.

## 항목 응답 필드

| 필드 | 타입 | 검색 | 비교 |
|---|---|---|---|
| `cafeId`, `name` | 문자열 | O | O |
| `address` | 문자열 또는 null. 공백 제거한 도로명 주소 우선 | O | O |
| `location` | 숫자 `lat`, `lng` 객체 또는 null | O | O |
| `distanceMeters` | 반올림한 정수 미터 또는 null. 기준점이나 위치 없음은 null | O | O |
| `wifiAvailable`, `outletAvailable` | Boolean 또는 null | O | O |
| `noiseLevel` | 문자열 또는 null | O | O |
| `businessHours` | 저장된 JSON 또는 null | O | O |
| `spaceInfoUpdatedAt` | ISO-8601 UTC 문자열 또는 null | O | O |
| `imageUrl` | 저장된 대표 이미지 상대 URL 또는 null | O | O |
| `sido`, `sigungu` | 문자열 또는 null | O | O |
| `visitPurposes` | 문자열 배열 또는 null. null과 []를 보존 | O | O |
| `wifiType`, `outletType` | 위 enum 문자열 또는 null | O | O |
| `seatType` | 문자열 또는 null | | O |
| `seatCount`, `singleSeatCount`, `doubleSeatCount`, `fourSeatCount`, `groupSeatCount` | 정수 또는 null. DB 값을 그대로 반환하며 0과 null 구분 | | O |
| `currentCongestion` | 이번 확장에서도 항상 null | | O |

공간 정보가 없더라도 카페 행은 유지한다. 대표 이미지는 MAIN만 반환하며 ADDITIONAL로 대체하지 않는다. 이미지 URL은 API 서버 기준으로 해석한다. 카페 비활성화나 이미지 변경 이후에는 이전 URL이 404일 수 있다. 유형별 좌석 수는 현재 남은 좌석 수가 아니다.

## 프런트엔드 요청 예시

```js
const filters = new URLSearchParams({ sido: '서울특별시', sigungu: '마포구' })
for (const purpose of ['STUDY', 'WORK']) filters.append('visitPurposes', purpose)
const { data: search } = await apiClient.get('/api/cafes', { params: filters })

const ids = new URLSearchParams()
for (const id of ['205', '101']) ids.append('cafeIds', id)
const { data: comparison } = await apiClient.get('/api/cafes/comparison', { params: ids })

const path = search.data.items[0]?.imageUrl
const imageUrl = path == null ? null : new URL(path, apiClient.defaults.baseURL).href
```

반복 키에는 쉼표나 `[]` 접미사를 붙이지 않는다. ID는 JavaScript Number로 변환하지 않고 문자열로 사용한다.
