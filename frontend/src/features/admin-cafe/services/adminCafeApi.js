import { apiClient } from '../../../shared/api/client'
import {
  getMockCafeSummary,
  getMockCafeList,
  getMockCafeDetail,
  createMockCafe,
  updateMockCafe,
  deleteMockCafe,
} from '../mocks/adminCafeMockService'
import { hasCafePatchChanges } from '../utils/cafePatchUtils'
import { hasCafeImageChanges, buildCafeImageOperationPlan } from '../utils/cafeImagePlan'
import { executeCafeImageOperations } from './adminCafeImageApi'

const isApiEnabled = !import.meta.env.DEV || import.meta.env.VITE_ADMIN_CAFE_API_ENABLED === 'true'
const BASE_PATH = '/api/admin/cafes'
export const isAdminCafeMockMode = !isApiEnabled

function resolveImageUrl(imageUrl) {
  if (typeof imageUrl !== 'string' || !imageUrl.trim()) return null
  try {
    const baseUrl = apiClient.defaults.baseURL || window.location.origin
    const url = new URL(imageUrl, new URL(baseUrl, window.location.origin))
    return ['http:', 'https:'].includes(url.protocol) ? url.href : null
  } catch {
    return null
  }
}

function normalizeCafeDetail(cafe) {
  if (!cafe) return cafe
  return {
    ...cafe,
    images: Array.isArray(cafe.images)
      ? cafe.images.map((image) => ({ ...image, imageUrl: resolveImageUrl(image.imageUrl) }))
      : [],
  }
}

export async function getAdminCafeSummary() {
  if (!isApiEnabled) return getMockCafeSummary()
  const response = await apiClient.get(`${BASE_PATH}/summary`)
  return response.data.data
}

export async function getAdminCafeList({
  q = '', region = '', registrationStatus = '', sort = 'CREATED_DESC', page = 0, size = 10,
} = {}) {
  const params = { q, region, registrationStatus, sort, page, size }
  if (!isApiEnabled) return getMockCafeList(params)
  const queryParams = Object.fromEntries(Object.entries(params).filter(
    ([, value]) => value !== '' && value !== null && value !== undefined,
  ))
  const response = await apiClient.get(BASE_PATH, { params: queryParams })
  return response.data.data
}

export async function getAdminCafeDetail(cafeId) {
  if (!isApiEnabled) return getMockCafeDetail(cafeId)
  const response = await apiClient.get(`${BASE_PATH}/${encodeURIComponent(cafeId)}`)
  return normalizeCafeDetail(response.data.data)
}

function createSaveError(detail) {
  const error = new Error(detail)
  error.response = { status: 400, data: { status: 400, code: 'INVALID_INPUT_VALUE', detail } }
  return error
}

export async function createAdminCafe(payload) {
  if (!isApiEnabled) return createMockCafe(payload)
  const plan = buildCafeImageOperationPlan(payload.images, [], [])
  let response
  try {
    response = await apiClient.post(BASE_PATH, payload.request)
  } catch (error) {
    if (!error?.response || error.response.status >= 500) {
      const uncertain = new Error('카페 등록 결과를 확인할 수 없습니다. 목록에서 저장 여부를 확인한 후 다시 등록해 주세요.', { cause: error })
      uncertain.saveOutcomeUnknown = true
      throw uncertain
    }
    throw error
  }
  const savedCafe = response?.data?.data
  const cafeId = savedCafe?.cafeId
  if (!cafeId) {
    const error = new Error('카페 등록 결과에서 ID를 확인할 수 없습니다. 카페 목록에서 저장 여부를 확인해 주세요.')
    error.saveOutcomeUnknown = true
    throw error
  }
  const imageOperations = await executeCafeImageOperations(cafeId, plan)
  return { ...savedCafe, cafeInfoSaved: true, imageOperations }
}

export async function updateAdminCafe(cafeId, payload) {
  if (!isApiEnabled) return updateMockCafe(cafeId, payload)
  const hasPatch = hasCafePatchChanges(payload.patch)
  const hasImages = hasCafeImageChanges(payload.images)
  if (!hasPatch && !hasImages) throw createSaveError('저장할 정보 변경사항이 없습니다.')

  let plan = []
  if (hasImages) {
    // 모든 이미지 계획을 먼저 검증하고, 실패하면 PATCH도 실행하지 않는다.
    const currentCafe = await getAdminCafeDetail(cafeId)
    if (!Array.isArray(payload.images?.existingImages)) {
      throw createSaveError('기존 이미지 정보가 없습니다. 다시 조회해 주세요.')
    }
    plan = buildCafeImageOperationPlan(payload.images, currentCafe.images, payload.images.existingImages)
  }
  let savedCafe = { cafeId: String(cafeId) }
  if (hasPatch) {
    try {
      const response = await apiClient.patch(`${BASE_PATH}/${encodeURIComponent(cafeId)}`, payload.patch)
      savedCafe = response.data.data
    } catch (error) {
      if (!error?.response || error.response.status >= 500) {
        const uncertain = new Error('카페 수정 결과를 확인할 수 없습니다. 상세 정보를 다시 확인한 후 필요한 변경만 진행해 주세요.', { cause: error })
        uncertain.saveOutcomeUnknown = true
        throw uncertain
      }
      throw error
    }
  }
  const imageOperations = await executeCafeImageOperations(cafeId, plan)
  return { ...savedCafe, cafeId: String(cafeId), cafeInfoSaved: hasPatch, imageOperations }
}

export async function deleteAdminCafe(cafeId) {
  if (!isApiEnabled) return deleteMockCafe(cafeId)
  const response = await apiClient.delete(`${BASE_PATH}/${encodeURIComponent(cafeId)}`)
  return response.data.data
}
