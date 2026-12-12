
/**
 * 관리자 카페 등록 및 수정 공통 상수
 *
 * Backend API 및 DB 협의 결과에 따라
 * 일부 항목의 값이 변경될 수 있다.
 */

// 요일
export const WEEKDAY_OPTIONS = [
  { value: 'mon', label: '월요일' },
  { value: 'tue', label: '화요일' },
  { value: 'wed', label: '수요일' },
  { value: 'thu', label: '목요일' },
  { value: 'fri', label: '금요일' },
  { value: 'sat', label: '토요일' },
  { value: 'sun', label: '일요일' },
]

// 좌석 구성
export const SEAT_OPTIONS = [
  {
    key: 'singleSeatCount',
    label: '1인석',
  },
  {
    key: 'doubleSeatCount',
    label: '2인석',
  },
  {
    key: 'fourSeatCount',
    label: '4인석',
  },
  {
    key: 'groupSeatCount',
    label: '단체석',
  },
]

// 콘센트 이용 환경
export const OUTLET_OPTIONS = [
  {
    value: 'ALL',
    label: '전 좌석 이용 가능',
  },
  {
    value: 'PARTIAL',
    label: '일부 좌석 이용 가능',
  },
  {
    value: 'NONE',
    label: '콘센트 없음',
  },
]

// Wi-Fi 이용 환경
export const WIFI_OPTIONS = [
  {
    value: 'OPEN',
    label: '비밀번호 없이 이용 가능',
  },
  {
    value: 'PASSWORD_REQUIRED',
    label: '비밀번호 필요',
  },
  {
    value: 'NONE',
    label: 'Wi-Fi 없음',
  },
]

// 소음 수준
export const NOISE_OPTIONS = [
  {
    value: 'QUIET',
    label: '조용함',
  },
  {
    value: 'NORMAL',
    label: '보통',
  },
  {
    value: 'LOUD',
    label: '시끄러움',
  },
  {
    value: '',
    label: '확인 필요',
  },
]

// 방문 목적
export const VISIT_PURPOSE_OPTIONS = [
  {
    value: 'STUDY',
    label: '공부',
  },
  {
    value: 'WORK',
    label: '업무',
  },
  {
    value: 'CONVERSATION',
    label: '대화',
  },
  {
    value: 'REST',
    label: '휴식',
  },
]

// 이미지 등록 제한 (임시 정책)
export const IMAGE_LIMITS = Object.freeze({
  MAX_MAIN_IMAGES: 1,
  MAX_ADDITIONAL_IMAGES: 4,
  MAX_TOTAL_IMAGES: 5,
  MAX_FILE_SIZE: 5 * 1024 * 1024,
  ACCEPTED_TYPES: [
    'image/jpeg',
    'image/png',
    'image/webp',
  ],
})

// 입력값 길이 제한
export const INPUT_LIMITS = Object.freeze({
  CAFE_NAME: 200,
})