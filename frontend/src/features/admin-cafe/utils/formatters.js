
const WEEKDAYS = [
  'mon',
  'tue',
  'wed',
  'thu',
  'fri',
  'sat',
  'sun',
]

const WEEKDAY_LABELS = {
  mon: '월',
  tue: '화',
  wed: '수',
  thu: '목',
  fri: '금',
  sat: '토',
  sun: '일',
}

/**
 * 날짜 표시
 * ISO 8601 → YYYY.MM.DD (한국 시간 기준)
 */
export function formatDate(value) {
  if (!value) {
    return '-'
  }

  const date = new Date(value)

  if (Number.isNaN(date.getTime())) {
    return '-'
  }

  return new Intl.DateTimeFormat('ko-KR', {
    timeZone: 'Asia/Seoul',
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
  })
    .format(date)
    .replace(/\s/g, '')
    .replace(/\.$/, '')
}

/** ISO 8601 → YYYY-MM-DD HH:mm (한국 시간 기준) */
export function formatDateTime(value) {
  const date = new Date(value ?? '')

  if (!value || Number.isNaN(date.getTime())) {
    return '-'
  }

  return new Intl.DateTimeFormat('sv-SE', {
    timeZone: 'Asia/Seoul',
    dateStyle: 'short',
    timeStyle: 'short',
  }).format(date)
}

/**
 * 도로명 주소를 우선 표시한다.
 */
export function formatAddress(cafe) {
  const baseAddress =
    cafe?.roadAddress?.trim() ||
    cafe?.address?.trim() ||
    ''

  const detailAddress =
    cafe?.detailAddress?.trim() || ''

  return [baseAddress, detailAddress]
    .filter(Boolean)
    .join(' ') || '주소 정보 없음'
}

/**
 * 좌석 수 표시
 * 0석과 정보 없음(null)을 구분한다.
 */
export function formatSeatCount(value) {
  if (
    !Number.isInteger(value) ||
    value < 0
  ) {
    return '정보 없음'
  }

  return `${value.toLocaleString('ko-KR')}석`
}

/**
 * 목록용 영업시간 요약
 *
 * 모든 요일이 동일하면 하나의 영업시간으로 표시하고,
 * 서로 다르면 요일별 영업시간이 다름을 안내한다.
 */
export function formatBusinessHours(businessHours) {
  if (
    !businessHours ||
    typeof businessHours !== 'object' ||
    Array.isArray(businessHours)
  ) {
    return '정보 없음'
  }

  const entries = WEEKDAYS
    .map((day) => ({
      day,
      hours: businessHours[day],
    }))
    .filter(
      ({ hours }) =>
        typeof hours === 'string' &&
        hours.trim() !== '',
    )

  if (entries.length === 0) {
    return '정보 없음'
  }

  if (entries.length === 1) {
    const { day, hours } = entries[0]

    return `${WEEKDAY_LABELS[day]} ${
      hours === 'CLOSED' ? '휴무' : hours
    }`
  }

  if (entries.length < WEEKDAYS.length) {
    return '일부 요일 정보 등록'
  }

  const uniqueHours = new Set(
    entries.map(({ hours }) => hours),
  )

  if (uniqueHours.size === 1) {
    const hours = entries[0].hours

    return hours === 'CLOSED'
      ? '매일 휴무'
      : `매일 ${hours}`
  }

  return '요일별 상이'
}
