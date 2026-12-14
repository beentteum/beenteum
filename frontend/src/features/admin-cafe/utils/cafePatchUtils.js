import {
  mapCafeFormToRequest,
} from './cafeFormUtils'

const ROOT_FIELDS = [
  'name',
  'phoneNumber',
  'address',
  'roadAddress',
  'detailAddress',
]

const LOCATION_FIELDS = [
  'lat',
  'lng',
]

const SPACE_FIELDS = [
  'seatType',
  'seatCount',
  'outletType',
  'wifiType',
  'noiseLevel',
]

const SEAT_FIELDS = [
  'singleSeatCount',
  'doubleSeatCount',
  'fourSeatCount',
  'groupSeatCount',
]

const WEEKDAY_FIELDS = [
  'mon',
  'tue',
  'wed',
  'thu',
  'fri',
  'sat',
  'sun',
]

/**
 * 객체에 실제 변경 필드가 존재하는지 확인한다.
 */
function hasFields(value) {
  return Object.keys(value).length > 0
}

/**
 * 지정된 필드만 비교하여 변경된 값을 추출한다.
 *
 * null과 0을 구분하고 변경되지 않은 값은 제외한다.
 */
function collectChangedFields(
  previous,
  current,
  fields,
) {
  const result = {}

  for (const field of fields) {
    const previousValue =
      previous?.[field] ?? null

    const currentValue =
      current?.[field] ?? null

    if (previousValue !== currentValue) {
      result[field] = currentValue
    }
  }

  return result
}

/**
 * 방문 목적의 실제 선택값 변경 여부를 확인한다.
 *
 * 선택 순서만 달라진 경우 변경으로 처리하지 않는다.
 */
function hasVisitPurposeChanges(
  previous,
  current,
) {
  if (previous == null || current == null) {
    return (previous ?? null) !== (current ?? null)
  }

  const previousValues = [
    ...new Set(previous ?? []),
  ].sort()

  const currentValues = [
    ...new Set(current ?? []),
  ].sort()

  return (
    JSON.stringify(previousValues) !==
    JSON.stringify(currentValues)
  )
}

/**
 * 요일별 영업시간 변경사항을 추출한다.
 *
 * 기존 영업시간 제거 시 해당 요일에 null을 전달한다.
 * 변경하지 않은 요일은 요청에서 제외한다.
 */
function buildBusinessHoursPatch(
  previous,
  current,
) {
  return collectChangedFields(
    previous,
    current,
    WEEKDAY_FIELDS,
  )
}

/**
 * 좌석 구성 변경사항을 추출한다.
 */
function buildSeatCompositionPatch(
  previous,
  current,
) {
  return collectChangedFields(
    previous,
    current,
    SEAT_FIELDS,
  )
}

/**
 * 공간 정보 PATCH 요청을 생성한다.
 */
function buildSpaceInfoPatch(
  previous,
  current,
) {
  const patch = collectChangedFields(
    previous,
    current,
    SPACE_FIELDS,
  )

  const businessHoursPatch =
    buildBusinessHoursPatch(
      previous?.businessHours,
      current?.businessHours,
    )

  if (hasFields(businessHoursPatch)) {
    patch.businessHours = businessHoursPatch
  }

  const seatCompositionPatch =
    buildSeatCompositionPatch(
      previous?.seatComposition,
      current?.seatComposition,
    )

  if (hasFields(seatCompositionPatch)) {
    patch.seatComposition =
      seatCompositionPatch
  }

  if (
    hasVisitPurposeChanges(
      previous?.visitPurposes,
      current?.visitPurposes,
    )
  ) {
    patch.visitPurposes = current?.visitPurposes == null
      ? null
      : [...new Set(current.visitPurposes)]
  }

  return patch
}

/**
 * 최초 Form 데이터와 현재 Form 데이터를 비교하여
 * Backend PATCH 요청 객체를 생성한다.
 *
 * - 변경되지 않은 필드 제외
 * - 명시적 null 유지
 * - 숫자 0 유지
 * - 중첩 객체의 변경 필드만 포함
 * - 지역 및 이미지 정보 제외
 */
export function buildCafePatchRequest(
  initialForm,
  currentForm,
) {
  const previous =
    mapCafeFormToRequest(initialForm)

  const current =
    mapCafeFormToRequest(currentForm)

  const patch = collectChangedFields(
    previous,
    current,
    ROOT_FIELDS,
  )

  const locationPatch =
    collectChangedFields(
      previous.location,
      current.location,
      LOCATION_FIELDS,
    )

  if (hasFields(locationPatch)) {
    patch.location = locationPatch
  }

  const spaceInfoPatch =
    buildSpaceInfoPatch(
      previous.spaceInfo,
      current.spaceInfo,
    )

  if (hasFields(spaceInfoPatch)) {
    patch.spaceInfo = spaceInfoPatch
  }

  return patch
}

/**
 * 실제 PATCH 요청이 필요한지 확인한다.
 */
export function hasCafePatchChanges(patch) {
  return Boolean(
    patch &&
    typeof patch === 'object' &&
    !Array.isArray(patch) &&
    hasFields(patch),
  )
}
