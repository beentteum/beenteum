import {
  WEEKDAY_OPTIONS,
  SEAT_OPTIONS,
  OUTLET_OPTIONS,
  WIFI_OPTIONS,
  NOISE_OPTIONS,
  VISIT_PURPOSE_OPTIONS,
  IMAGE_LIMITS,
  INPUT_LIMITS,
} from './cafeFormConstants'

/**
 * 관리자 카페 등록 및 수정 입력값 검증
 *
 * 오류는 필드별 객체 형태로 반환한다.
 * 오류가 없으면 빈 객체를 반환한다.
 */

const TIME_PATTERN = /^([01]\d|2[0-3]):[0-5]\d$/

const PHONE_PATTERN =
  /^(?:\+82[- ]?)?0?\d{1,3}[- ]?\d{3,4}[- ]?\d{4}$/

const MAX_INTEGER = 2147483647

function isEmpty(value) {
  return (
    value == null ||
    String(value).trim() === ''
  )
}

/**
 * 허용된 선택값인지 확인
 */
function isValidOption(value, options) {
  return (
    isEmpty(value) ||
    options.some(
      (option) => option.value === value,
    )
  )
}

/**
 * 좌석 수 검증
 *
 * PostgreSQL INTEGER 범위 내의
 * 0 이상 정수만 허용한다.
 */
function isValidSeatCount(value) {
  if (isEmpty(value)) {
    return true
  }

  if (!/^\d+$/.test(String(value).trim())) {
    return false
  }

  const number = Number(value)

  return (
    Number.isSafeInteger(number) &&
    number >= 0 &&
    number <= MAX_INTEGER
  )
}

/**
 * 기본 정보 검증
 */
export function validateBasicInfo(form) {
  const errors = {}

  const name = String(
    form.name ?? '',
  ).trim()

  if (!name) {
    errors.name = '카페명을 입력해 주세요.'
  } else if (
    name.length > INPUT_LIMITS.CAFE_NAME
  ) {
    errors.name =
      `카페명은 ${INPUT_LIMITS.CAFE_NAME}자 이하로 입력해 주세요.`
  }

  // 연락처
  if (
    !isEmpty(form.phoneNumber) &&
    !PHONE_PATTERN.test(
      String(form.phoneNumber).trim(),
    )
  ) {
    errors.phoneNumber =
      '올바른 전화번호를 입력해 주세요.'
  }

  // 기본 주소
  if (
    isEmpty(form.address) &&
    isEmpty(form.roadAddress)
  ) {
    errors.address =
      '카페 주소를 입력해 주세요.'
  }

  // 위도 및 경도
  const lat = form.location?.lat
  const lng = form.location?.lng

  if (isEmpty(lat) || isEmpty(lng)) {
    errors.location =
      '주소에 해당하는 위치 정보가 필요합니다.'
  } else {
    const latitude = Number(lat)
    const longitude = Number(lng)

    if (
      !Number.isFinite(latitude) ||
      latitude < -90 ||
      latitude > 90
    ) {
      errors['location.lat'] =
        '위도는 -90 이상 90 이하로 입력해 주세요.'
    }

    if (
      !Number.isFinite(longitude) ||
      longitude < -180 ||
      longitude > 180
    ) {
      errors['location.lng'] =
        '경도는 -180 이상 180 이하로 입력해 주세요.'
    }
  }

  return errors
}

/**
 * 요일별 영업시간 검증
 *
 * 양쪽 시간 모두 미입력: 정보 없음
 * 한쪽 시간만 입력: 오류
 * 휴무일: 시간 검증 제외
 */
export function validateBusinessHours(
  businessHours,
) {
  const errors = {}

  for (const { value: day, label }
    of WEEKDAY_OPTIONS) {
    const hours = businessHours?.[day]

    if (!hours || hours.isClosed) {
      continue
    }

    const { openTime, closeTime } = hours

    const hasOpenTime = !isEmpty(openTime)
    const hasCloseTime = !isEmpty(closeTime)

    if (!hasOpenTime && !hasCloseTime) {
      continue
    }

    if (!hasOpenTime || !hasCloseTime) {
      errors[`businessHours.${day}`] =
        `${label} 영업 시작 및 종료 시간을 모두 입력해 주세요.`

      continue
    }

    if (
      !TIME_PATTERN.test(openTime) ||
      !TIME_PATTERN.test(closeTime)
    ) {
      errors[`businessHours.${day}`] =
        `${label} 영업시간 형식이 올바르지 않습니다.`

      continue
    }

    if (openTime === closeTime) {
      errors[`businessHours.${day}`] =
        `${label} 시작 시간과 종료 시간이 같을 수 없습니다.`
    }
  }

  return errors
}

/**
 * 좌석 정보 검증
 */
export function validateSeatInfo(form) {
  const errors = {}

  if (!isValidSeatCount(form.seatCount)) {
    errors.seatCount =
      '전체 좌석 수는 0 이상의 정수로 입력해 주세요.'
  }

  let hasInvalidComposition = false

  for (const { key, label } of SEAT_OPTIONS) {
    const value = form.seatComposition?.[key]

    if (!isValidSeatCount(value)) {
      errors[`seatComposition.${key}`] =
        `${label}은 0 이상의 정수로 입력해 주세요.`

      hasInvalidComposition = true
    }
  }

  const seatValues = SEAT_OPTIONS.map(
    ({ key }) => form.seatComposition?.[key],
  )

  const hasComposition = seatValues.some(
    (value) => !isEmpty(value),
  )

  const hasCompleteComposition = seatValues.every(
    (value) => !isEmpty(value),
  )

  if (
    hasComposition &&
    !hasInvalidComposition &&
    !errors.seatCount
  ) {
    const compositionTotal = seatValues.reduce(
      (total, value) =>
        total + (
          isEmpty(value) ? 0 : Number(value)
        ),
      0,
    )

    if (compositionTotal > MAX_INTEGER) {
      errors.seatComposition =
        '좌석 구성 합계가 허용 범위를 초과했습니다.'
    } else if (
      !isEmpty(form.seatCount)
    ) {
      const seatCount = Number(form.seatCount)

      if (compositionTotal > seatCount) {
        errors.seatComposition =
          '좌석 구성 합계가 전체 좌석 수를 초과할 수 없습니다.'
      } else if (
        hasCompleteComposition &&
        compositionTotal !== seatCount
      ) {
        errors.seatComposition =
          '좌석 구성 합계와 전체 좌석 수가 일치해야 합니다.'
      }
    }
  }

  return errors
}

/**
 * 편의시설 및 공간 환경 검증
 */
export function validateFacilities(form) {
  const errors = {}

  if (
    !isValidOption(
      form.outletType,
      OUTLET_OPTIONS,
    )
  ) {
    errors.outletType =
      '올바른 콘센트 이용 유형을 선택해 주세요.'
  }

  if (
    !isValidOption(
      form.wifiType,
      WIFI_OPTIONS,
    )
  ) {
    errors.wifiType =
      '올바른 Wi-Fi 이용 유형을 선택해 주세요.'
  }

  if (
    !isValidOption(
      form.noiseLevel,
      NOISE_OPTIONS,
    )
  ) {
    errors.noiseLevel =
      '올바른 소음 수준을 선택해 주세요.'
  }

  const allowedPurposes =
    VISIT_PURPOSE_OPTIONS.map(
      ({ value }) => value,
    )

  if (
    form.visitPurposes != null && (
      !Array.isArray(form.visitPurposes) ||
      form.visitPurposes.some(
        (purpose) => !allowedPurposes.includes(purpose),
      )
    )
  ) {
    errors.visitPurposes =
      '올바른 방문 목적을 선택해 주세요.'
  }

  return errors
}

/**
 * 이미지 파일 개별 검증
 *
 * 유효한 파일이면 null을 반환한다.
 */
export function validateImageFile(file) {
  if (!file) {
    return null
  }

  if (
    !IMAGE_LIMITS.ACCEPTED_TYPES.includes(
      file.type,
    )
  ) {
    return (
      'JPEG, PNG, WEBP 형식의 이미지만 등록할 수 있습니다.'
    )
  }

  if (file.size <= 0) {
    return '비어 있는 이미지 파일은 등록할 수 없습니다.'
  }

  if (
    file.size > IMAGE_LIMITS.MAX_FILE_SIZE
  ) {
    return '이미지는 파일당 최대 5MB까지 등록할 수 있습니다.'
  }

  return null
}

/**
 * 대표 이미지 및 추가 이미지 검증
 */
export function validateImages(form) {
  const errors = {}

  const removedImageIds = new Set(
    (form.removedImageIds ?? []).map(String),
  )

  const existingImages = (
    form.existingImages ?? []
  ).filter(
    (image) =>
      !removedImageIds.has(
        String(image.imageId),
      ),
  )

  const existingMainCount =
    existingImages.filter(
      (image) => image.imageType === 'MAIN',
    ).length

  const existingAdditionalCount =
    existingImages.filter(
      (image) =>
        image.imageType === 'ADDITIONAL',
    ).length

  const additionalFiles =
    form.additionalImageFiles ?? []

  // 신규 대표 이미지는 기존 대표 이미지를 교체한다.
  const mainCount = form.mainImageFile
    ? 1
    : existingMainCount

  const additionalCount =
    existingAdditionalCount +
    additionalFiles.length

  if (
    mainCount >
    IMAGE_LIMITS.MAX_MAIN_IMAGES
  ) {
    errors.mainImageFile =
      '대표 이미지는 최대 1개만 등록할 수 있습니다.'
  }

  if (
    additionalCount >
    IMAGE_LIMITS.MAX_ADDITIONAL_IMAGES
  ) {
    errors.additionalImageFiles =
      '추가 이미지는 최대 4개까지 등록할 수 있습니다.'
  }

  if (
    mainCount + additionalCount >
    IMAGE_LIMITS.MAX_TOTAL_IMAGES
  ) {
    errors.images =
      '전체 이미지는 최대 5개까지 등록할 수 있습니다.'
  }

  const mainImageError =
    validateImageFile(form.mainImageFile)

  if (mainImageError) {
    errors.mainImageFile = mainImageError
  }

  additionalFiles.forEach((file, index) => {
    const error = validateImageFile(file)

    if (error) {
      errors[`additionalImageFiles.${index}`] =
        error
    }
  })

  const validIds = new Set(existingImages
    .filter((image) => image.imageType === 'ADDITIONAL')
    .map((image) => String(image.imageId)))

  for (const [id, file] of Object.entries(form.replacementImageFiles ?? {})) {
    if (!validIds.has(id)) {
      errors.images = '교체할 기존 이미지가 없습니다.'
      continue
    }
    const error = !file ? '교체 파일을 선택해 주세요.' : validateImageFile(file)
    if (error) errors[`replacementImageFiles.${id}`] = error
  }

  return errors
}

/**
 * 전체 Form 검증
 */
export function validateCafeForm(form) {
  return {
    ...validateBasicInfo(form),

    ...validateBusinessHours(
      form.businessHours,
    ),

    ...validateSeatInfo(form),

    ...validateFacilities(form),

    ...validateImages(form),
  }
}

/**
 * 유효성 검증 통과 여부
 */
export function isValidCafeForm(form) {
  const errors = validateCafeForm(form)

  return Object.keys(errors).length === 0
}
