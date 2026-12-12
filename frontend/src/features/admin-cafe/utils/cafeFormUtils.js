import { WEEKDAY_OPTIONS, SEAT_OPTIONS } from './cafeFormConstants'

// 빈 문자열과 숫자 0을 구분한다.
function toInputValue(value) {
  return value == null ? '' : String(value)
}

// 빈 문자열은 null로 변환한다.
function toNullableString(value) {
  const result = String(value ?? '').trim()

  return result === '' ? null : result
}

// 빈 숫자 입력값은 null로 변환한다.
// 유효성 검증은 별도의 validation 모듈에서 수행한다.
function toNullableNumber(value) {
  if (
    value == null ||
    String(value).trim() === ''
  ) {
    return null
  }

  const number = Number(value)

  if (!Number.isFinite(number)) {
    throw new Error('유효하지 않은 숫자 입력값입니다.')
  }

  return number
}

/**
 * 요일별 영업시간 초기값 생성
 */
function createEmptyBusinessHours() {
  return Object.fromEntries(
    WEEKDAY_OPTIONS.map(({ value }) => [
      value,
      {
        openTime: '',
        closeTime: '',
        isClosed: false,
      },
    ]),
  )
}

/**
 * 좌석 구성 초기값 생성
 */
function createEmptySeatComposition() {
  return Object.fromEntries(
    SEAT_OPTIONS.map(({ key }) => [
      key,
      '',
    ]),
  )
}

/**
 * 신규 카페 등록 Form 초기값
 */
export function createEmptyCafeForm() {
  return {
    name: '',
    phoneNumber: '',

    address: '',
    roadAddress: '',
    detailAddress: '',
    region: '',

    location: {
      lat: '',
      lng: '',
    },

    businessHours: createEmptyBusinessHours(),

    seatType: '',
    seatCount: '',
    seatComposition:
      createEmptySeatComposition(),

    outletType: '',
    wifiType: '',
    noiseLevel: '',

    visitPurposes: null,

    // 기존 이미지와 신규 이미지 파일을 분리한다.
    existingImages: [],
    mainImageFile: null,
    additionalImageFiles: [],
    removedImageIds: [],
    replacementImageFiles: {},
  }
}

/**
 * API 영업시간 → Form 영업시간
 *
 * 예시:
 * '09:00-22:00' → openTime, closeTime
 * 'CLOSED' → isClosed: true
 */
function mapBusinessHoursToForm(businessHours) {
  const result = createEmptyBusinessHours()

  for (const { value: day } of WEEKDAY_OPTIONS) {
    const hours = businessHours?.[day]

    if (hours === 'CLOSED') {
      result[day].isClosed = true
      continue
    }

    if (typeof hours !== 'string') {
      continue
    }

    const match = hours.match(
      /^(\d{2}:\d{2})-(\d{2}:\d{2})$/,
    )

    if (!match) {
      continue
    }

    result[day] = {
      openTime: match[1],
      closeTime: match[2],
      isClosed: false,
    }
  }

  return result
}

/**
 * 카페 상세 조회 결과 → 수정 Form 데이터
 */
export function mapCafeDetailToForm(cafe) {
  if (!cafe) {
    return createEmptyCafeForm()
  }

  const spaceInfo = cafe.spaceInfo ?? {}

  const seatComposition = Object.fromEntries(
    SEAT_OPTIONS.map(({ key }) => [
      key,
      toInputValue(
        spaceInfo.seatComposition?.[key],
      ),
    ]),
  )

  return {
    name: cafe.name ?? '',
    phoneNumber: cafe.phoneNumber ?? '',

    address: cafe.address ?? '',
    roadAddress: cafe.roadAddress ?? '',
    detailAddress: cafe.detailAddress ?? '',
    region: cafe.region ?? '',

    location: {
      lat: toInputValue(cafe.location?.lat),
      lng: toInputValue(cafe.location?.lng),
    },

    businessHours: mapBusinessHoursToForm(
      spaceInfo.businessHours,
    ),

    seatType: spaceInfo.seatType ?? '',

    seatCount: toInputValue(
      spaceInfo.seatCount,
    ),

    seatComposition,

    outletType: spaceInfo.outletType ?? '',
    wifiType: spaceInfo.wifiType ?? '',
    noiseLevel: spaceInfo.noiseLevel ?? '',

    visitPurposes: Array.isArray(
      spaceInfo.visitPurposes,
    )
      ? [...spaceInfo.visitPurposes]
      : null,

    existingImages: Array.isArray(cafe.images)
      ? structuredClone(cafe.images)
      : [],

    mainImageFile: null,
    additionalImageFiles: [],
    removedImageIds: [],
    replacementImageFiles: {},
  }
}

/**
 * Form 영업시간 → API 영업시간
 */
function mapBusinessHoursToRequest(
  businessHours,
) {
  const result = {}

  for (const { value: day } of WEEKDAY_OPTIONS) {
    const hours = businessHours?.[day]

    if (!hours) {
      continue
    }

    if (hours.isClosed) {
      result[day] = 'CLOSED'
      continue
    }

    if (
      hours.openTime &&
      hours.closeTime
    ) {
      result[day] =
        `${hours.openTime}-${hours.closeTime}`
    }
  }

  return Object.keys(result).length > 0
    ? result
    : null
}

/**
 * 전체 좌석 구성 합계 계산
 *
 * 각 항목은 해당 유형에 속하는 실제 좌석 수를
 * 의미한다. 테이블 개수가 아니다.
 */
export function calculateSeatTotal(
  seatComposition,
) {
  let total = 0
  let hasValue = false

  for (const { key } of SEAT_OPTIONS) {
    const value = toNullableNumber(
      seatComposition?.[key],
    )

    if (value !== null) {
      total += value
      hasValue = true
    }
  }

  return hasValue ? total : null
}

/**
 * 콘센트 상세 유형 → 기존 Boolean 필드
 */
export function mapOutletAvailability(
  outletType,
) {
  switch (outletType) {
    case 'ALL':
    case 'PARTIAL':
      return true

    case 'NONE':
      return false

    default:
      return null
  }
}

/**
 * Wi-Fi 상세 유형 → 기존 Boolean 필드
 */
export function mapWifiAvailability(
  wifiType,
) {
  switch (wifiType) {
    case 'OPEN':
    case 'PASSWORD_REQUIRED':
      return true

    case 'NONE':
      return false

    default:
      return null
  }
}

/**
 * Form 데이터 → API 요청 데이터
 *
 * 반드시 입력값 검증을 통과한 후 호출한다.
 *
 * 이미지 파일은 별도의 업로드 정책에 따라
 * 처리할 예정이므로 JSON 요청에서 제외한다.
 */
export function mapCafeFormToRequest(form) {
  const seatComposition = Object.fromEntries(
    SEAT_OPTIONS.map(({ key }) => [
      key,
      toNullableNumber(
        form.seatComposition?.[key],
      ),
    ]),
  )

  const lat = toNullableNumber(
    form.location?.lat,
  )

  const lng = toNullableNumber(
    form.location?.lng,
  )

  return {
    name: String(form.name ?? '').trim(),

    phoneNumber: toNullableString(
      form.phoneNumber,
    ),

    address: toNullableString(
      form.address,
    ),

    roadAddress: toNullableString(
      form.roadAddress,
    ),

    detailAddress: toNullableString(
      form.detailAddress,
    ),

    location:
      lat !== null && lng !== null
        ? { lat, lng }
        : null,

    spaceInfo: {
      businessHours:
        mapBusinessHoursToRequest(
          form.businessHours,
        ),

      seatType: toNullableString(
        form.seatType,
      ),

      seatCount: toNullableNumber(
        form.seatCount,
      ),

      seatComposition,

      outletType: toNullableString(
        form.outletType,
      ),

      wifiType: toNullableString(
        form.wifiType,
      ),

      noiseLevel: toNullableString(
        form.noiseLevel,
      ),

      visitPurposes: Array.isArray(
        form.visitPurposes,
      )
        ? [...new Set(form.visitPurposes)]
        : null,
    },
  }
}
