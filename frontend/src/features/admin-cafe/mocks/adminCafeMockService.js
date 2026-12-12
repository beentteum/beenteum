import { deriveCafeRegion } from '../utils/cafeRegion'
import { buildCafeImageOperationPlan } from '../utils/cafeImagePlan'

import {
  MOCK_CAFES,
  REGISTRATION_STATUS,
} from './adminCafeMock'

import {
  mapOutletAvailability,
  mapWifiAvailability,
} from '../utils/cafeFormUtils'
/**
 * 관리자 카페 관리 Mock 서비스
 *
 * 실제 Backend API 연결 전 개발 및 테스트 용도
 * 데이터 변경은 메모리에서만 이루어짐
 */

let cafes = structuredClone(MOCK_CAFES).map((cafe) => ({
  ...cafe, ...deriveCafeRegion(cafe.roadAddress, cafe.address),
}))

function getActiveCafes() {
  return cafes.filter((cafe) => cafe.status === 'ACTIVE')
}

function createError(status, code, detail) {
  const error = new Error(detail)

  error.response = {
    status,
    data: {
      type: 'about:blank',
      status,
      code,
      detail,
    },
  }

  return error
}

// 카페 현황 통계 조회
export async function getMockCafeSummary() {
  const activeCafes = getActiveCafes()

  return {
    totalCount: activeCafes.length,
    completedCount: activeCafes.filter(
      (cafe) =>
        cafe.registrationStatus === REGISTRATION_STATUS.COMPLETED,
    ).length,
    pendingCount: activeCafes.filter(
      (cafe) =>
        cafe.registrationStatus === REGISTRATION_STATUS.PENDING,
    ).length,
    needsUpdateCount: activeCafes.filter(
      (cafe) =>
        cafe.registrationStatus === REGISTRATION_STATUS.NEEDS_UPDATE,
    ).length,
  }
}

// 카페 목록 조회
export async function getMockCafeList({
  q = '',
  region = '',
  registrationStatus = '',
  sort = 'CREATED_DESC',
  page = 0,
  size = 10,
} = {}) {
  if (
    !Number.isInteger(page) ||
    page < 0 ||
    !Number.isInteger(size) ||
    size < 1 ||
    size > 100
  ) {
    throw createError(
      400,
      'INVALID_INPUT_VALUE',
      '페이지 정보가 올바르지 않습니다.',
    )
  }

  let result = getActiveCafes()

  const keyword = q.trim().toLowerCase()

  // 카페명 및 주소 검색
  if (keyword) {
    result = result.filter((cafe) =>
      [
        cafe.name,
        cafe.address,
        cafe.roadAddress,
        cafe.detailAddress,
      ].some((value) =>
        String(value ?? '')
          .toLowerCase()
          .includes(keyword),
      ),
    )
  }

  // 지역 필터
  if (region) {
    result = result.filter(
      (cafe) => cafe.sido === '서울특별시' && cafe.sigungu === region,
    )
  }

  // 정보 등록 상태 필터
  if (registrationStatus) {
    result = result.filter(
      (cafe) =>
        cafe.registrationStatus === registrationStatus,
    )
  }

  // 정렬
  result.sort((a, b) => {
    let order

    switch (sort) {
      case 'CREATED_ASC':
        order = new Date(a.createdAt) - new Date(b.createdAt)
        break

      case 'UPDATED_DESC':
        order = new Date(b.updatedAt) - new Date(a.updatedAt)
        break

      case 'NAME_ASC':
        order = a.name.localeCompare(b.name, 'ko')
        break

      case 'CREATED_DESC':
        order = new Date(b.createdAt) - new Date(a.createdAt)
        break

      default:
        throw createError(
          400,
          'INVALID_INPUT_VALUE',
          '정렬 조건이 올바르지 않습니다.',
        )
    }

    return order || a.cafeId.localeCompare(
      b.cafeId,
      undefined,
      { numeric: true },
    )
  })

  // 페이지네이션
  const totalElements = result.length
  const totalPages = Math.ceil(totalElements / size)
  const startIndex = page * size
  const endIndex = startIndex + size

  const items = result
    .slice(startIndex, endIndex)
    .map((cafe) => ({
      cafeId: cafe.cafeId,
      name: cafe.name,
      address: cafe.address,
      roadAddress: cafe.roadAddress,
      region: cafe.region,
      sido: cafe.sido,
      sigungu: cafe.sigungu,
      sigunguCode: cafe.sigunguCode,
      businessHours: cafe.spaceInfo?.businessHours ?? null,
      seatCount: cafe.spaceInfo?.seatCount ?? null,
      registrationStatus: cafe.registrationStatus,
      createdAt: cafe.createdAt,
      updatedAt: cafe.updatedAt,
    }))

  return {
    items: structuredClone(items),
    page,
    size,
    totalElements,
    totalPages,
    hasNext: endIndex < totalElements,
  }
}

// 카페 상세 조회
export async function getMockCafeDetail(cafeId) {
  const cafe = getActiveCafes().find(
    (item) => item.cafeId === String(cafeId),
  )

  if (!cafe) {
    throw createError(
      404,
      'RESOURCE_NOT_FOUND',
      '요청한 카페를 찾을 수 없습니다.',
    )
  }

  return structuredClone(cafe)
}

// 카페 삭제 (Soft Delete)
export async function deleteMockCafe(cafeId) {
  const cafe = getActiveCafes().find(
    (item) => item.cafeId === String(cafeId),
  )

  if (!cafe) {
    throw createError(
      404,
      'RESOURCE_NOT_FOUND',
      '요청한 카페를 찾을 수 없습니다.',
    )
  }

  cafe.status = 'INACTIVE'
  cafe.updatedAt = new Date().toISOString()

  return null
}

// Mock 데이터 초기화
export function resetMockCafes() {
  cafes = structuredClone(MOCK_CAFES)
}

/**
 * 중복되지 않는 신규 카페 ID 생성
 *
 * 비활성 카페의 ID도 재사용하지 않는다.
 */
function generateCafeId() {
  const maxId = cafes.reduce(
    (max, cafe) => {
      const id = BigInt(cafe.cafeId)

      return id > max ? id : max
    },
    0n,
  )

  return String(maxId + 1n)
}

/**
 * Mock 이미지 파일을 Data URL로 변환한다.
 *
 * 실제 서버에 업로드하지 않고
 * 브라우저 메모리에서만 관리한다.
 */
function readImageAsDataUrl(file) {
  return new Promise((resolve, reject) => {
    const reader = new FileReader()

    reader.onload = () => {
      resolve(String(reader.result))
    }

    reader.onerror = () => {
      reject(
        createError(
          500,
          'INTERNAL_SERVER_ERROR',
          '이미지 파일을 읽지 못했습니다.',
        ),
      )
    }

    reader.onabort = () => {
      reject(
        createError(
          500,
          'INTERNAL_SERVER_ERROR',
          '이미지 파일 읽기가 중단되었습니다.',
        ),
      )
    }

    reader.readAsDataURL(file)
  })
}

/**
 * 신규 Mock 이미지 생성
 */
async function createMockImage(
  file,
  imageType,
) {
  return {
    imageId: crypto.randomUUID(),
    imageUrl: await readImageAsDataUrl(file),
    imageType,
    originalFilename: file.name,
    sortOrder: 0,
    createdAt: new Date().toISOString(),
  }
}

/** 기존 이미지 교체·삭제 및 신규 등록을 Mock에서도 동일하게 처리한다. */
async function buildMockImages(existingImages = [], imageChanges = {}) {
  const plan = buildCafeImageOperationPlan(
    imageChanges,
    existingImages,
    imageChanges.existingImages ?? existingImages,
  )
  let images = structuredClone(existingImages)
  for (const item of plan) {
    switch (item.kind) {
      case 'PUT': {
        const imageUrl = await readImageAsDataUrl(item.file)
        images = images.map((image) => String(image.imageId) === item.imageId
          ? { ...image, imageUrl, originalFilename: item.file.name }
          : image)
        break
      }
      case 'DELETE':
        images = images.filter((image) => String(image.imageId) !== item.imageId)
        break
      case 'POST': {
        const image = await createMockImage(item.file, item.imageType)
        images.push({ ...image, sortOrder: item.sortOrder })
        break
      }
    }
  }
  return images.sort((a, b) => a.sortOrder - b.sortOrder)
}

/**
 * 기존 검색·비교 기능과의 호환성을 위해
 * 상세 유형에 따른 Boolean 값을 생성한다.
 */
function buildMockSpaceInfo(
  spaceInfo = {},
  previousSpaceInfo = {},
) {
  const nextSpaceInfo = {
    ...previousSpaceInfo,
    ...structuredClone(spaceInfo),
  }

  if (
    Object.hasOwn(
      spaceInfo,
      'outletType',
    )
  ) {
    nextSpaceInfo.outletAvailable =
      mapOutletAvailability(
        spaceInfo.outletType,
      )
  }

  if (
    Object.hasOwn(
      spaceInfo,
      'wifiType',
    )
  ) {
    nextSpaceInfo.wifiAvailable =
      mapWifiAvailability(
        spaceInfo.wifiType,
      )
  }

  return nextSpaceInfo
}

/**
 * Mock 카페 저장 요청의 기본값 검증
 */
function validateMockCafeRequest(request) {
  if (
    !request ||
    typeof request.name !== 'string' ||
    !request.name.trim() ||
    request.name.trim().length > 200
  ) {
    throw createError(
      400,
      'INVALID_INPUT_VALUE',
      '올바른 카페명을 입력해 주세요.',
    )
  }

  if (
    !request.address?.trim() &&
    !request.roadAddress?.trim()
  ) {
    throw createError(
      400,
      'INVALID_INPUT_VALUE',
      '카페 주소를 입력해 주세요.',
    )
  }

  const lat = request.location?.lat
  const lng = request.location?.lng

  if (
    !Number.isFinite(lat) ||
    !Number.isFinite(lng) ||
    lat < -90 ||
    lat > 90 ||
    lng < -180 ||
    lng > 180
  ) {
    throw createError(
      400,
      'INVALID_INPUT_VALUE',
      '올바른 카페 위치 정보를 입력해 주세요.',
    )
  }
}

/**
 * 신규 카페 등록
 */
export async function createMockCafe({
  request,
  images = {},
}) {
  validateMockCafeRequest(request)

  const savedImages =
    await buildMockImages(
      [],
      images,
    )

  const cafeId = generateCafeId()
  const now = new Date().toISOString()

  const newCafe = {
    cafeId,

    name: request.name.trim(),
    phoneNumber:
      request.phoneNumber ?? null,

    address:
      request.address ?? null,

    roadAddress:
      request.roadAddress ?? null,

    detailAddress:
      request.detailAddress ?? null,

    ...deriveCafeRegion(request.roadAddress, request.address),

    location: structuredClone(
      request.location,
    ),

    status: 'ACTIVE',

    registrationStatus:
      REGISTRATION_STATUS.PENDING,

    spaceInfo: buildMockSpaceInfo(
      request.spaceInfo ?? {},
    ),

    images: savedImages,

    createdAt: now,
    updatedAt: now,
  }

  cafes = [
    ...cafes,
    newCafe,
  ]

  return {
    cafeId,
  }
}

/**
 * 기존 카페 정보 수정
 *
 * 현재 Mock Form은 전체 입력값을 전달한다.
 * 실제 PATCH 변경 필드 처리는 추후 확정한다.
 */
export async function updateMockCafe(
  cafeId,
  {
    request,
    images = {},
  },
) {
  const targetId = String(cafeId)

  const cafe = getActiveCafes().find(
    (item) =>
      item.cafeId === targetId,
  )

  if (!cafe) {
    throw createError(
      404,
      'RESOURCE_NOT_FOUND',
      '요청한 카페를 찾을 수 없습니다.',
    )
  }

  validateMockCafeRequest(request)

  const savedImages =
    await buildMockImages(
      cafe.images ?? [],
      images,
    )

  // 이미지 처리 중 삭제된 카페인지 다시 확인한다.
  const currentCafe =
    getActiveCafes().find(
      (item) =>
        item.cafeId === targetId,
    )

  if (!currentCafe) {
    throw createError(
      404,
      'RESOURCE_NOT_FOUND',
      '요청한 카페를 찾을 수 없습니다.',
    )
  }

  // 이미지 처리까지 성공한 후 데이터를 갱신한다.
  const updatedCafe = {
    ...currentCafe,

    name: request.name.trim(),

    phoneNumber:
      request.phoneNumber ?? null,

    address:
      request.address ?? null,

    roadAddress:
      request.roadAddress ?? null,

    detailAddress:
      request.detailAddress ?? null,

    ...deriveCafeRegion(request.roadAddress, request.address),

    location: structuredClone(
      request.location,
    ),

    spaceInfo: buildMockSpaceInfo(
      request.spaceInfo ?? {},
      currentCafe.spaceInfo ?? {},
    ),

    images: savedImages,

    updatedAt: new Date().toISOString(),
  }

  cafes = cafes.map((item) =>
    item.cafeId === targetId
      ? updatedCafe
      : item,
  )

  return {
    cafeId: targetId,
  }
}
