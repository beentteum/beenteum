import { apiClient } from '../../../shared/api/client'

// 개발 중에는 Mock 으로 화면 흐름을 먼저 확인한다.
// 실제 API 연결: frontend/.env.local 에 VITE_FIELD_AUTH_API_ENABLED=true (로그인도 실제 API 여야 함)
export const fieldAuthMockMode = import.meta.env.DEV
  && import.meta.env.VITE_FIELD_AUTH_API_ENABLED !== 'true'

const VISIT_KEY = 'beenteum-visit'
const MOCK_TTL_SECONDS = 15 * 60
const wait = (ms = 600) => new Promise((resolve) => setTimeout(resolve, ms))

/** 화면에서 분기할 오류 종류 */
export const FieldAuthErrorType = {
  INVALID_QR: 'INVALID_QR',
  OUT_OF_RANGE: 'OUT_OF_RANGE',
  COOLDOWN: 'COOLDOWN',
  LOGIN_REQUIRED: 'LOGIN_REQUIRED',
  LOCATION_DENIED: 'LOCATION_DENIED',
  LOCATION_UNAVAILABLE: 'LOCATION_UNAVAILABLE',
  NETWORK: 'NETWORK',
  UNKNOWN: 'UNKNOWN',
}

export class FieldAuthError extends Error {
  constructor(type, message) {
    super(message)
    this.type = type
  }
}

const CODE_TO_TYPE = {
  INVALID_QR_CODE: FieldAuthErrorType.INVALID_QR,
  LOCATION_OUT_OF_RANGE: FieldAuthErrorType.OUT_OF_RANGE,
  REPORT_COOLDOWN: FieldAuthErrorType.COOLDOWN,
  UNAUTHORIZED: FieldAuthErrorType.LOGIN_REQUIRED,
  EXPIRED_TOKEN: FieldAuthErrorType.LOGIN_REQUIRED,
  INVALID_TOKEN: FieldAuthErrorType.LOGIN_REQUIRED,
}

/** axios 오류 → FieldAuthError (서버 detail 문구를 그대로 보여준다) */
export function toFieldAuthError(error) {
  if (error instanceof FieldAuthError) return error
  const response = error?.response
  if (response) {
    const data = response.data || {}
    const type = CODE_TO_TYPE[data.code]
      ?? (response.status === 401 ? FieldAuthErrorType.LOGIN_REQUIRED : FieldAuthErrorType.UNKNOWN)
    const fallback = type === FieldAuthErrorType.LOGIN_REQUIRED
      ? '로그인 후 현장 인증을 할 수 있어요.'
      : '인증을 처리하지 못했어요. 잠시 후 다시 시도해 주세요.'
    return new FieldAuthError(type, data.detail || fallback)
  }
  if (error?.code === 'ERR_NETWORK') {
    return new FieldAuthError(FieldAuthErrorType.NETWORK, '서버에 연결할 수 없어요. 네트워크를 확인해 주세요.')
  }
  return new FieldAuthError(FieldAuthErrorType.UNKNOWN, error?.message || '인증을 처리하지 못했어요.')
}

function saveVisit(result) {
  try {
    sessionStorage.setItem(VISIT_KEY, JSON.stringify({
      visitToken: result.visitToken,
      cafeId: result.cafeId,
      cafeName: result.cafeName,
      expiresAt: result.expiresAt,
    }))
  } catch {
    // 저장 실패해도 인증 결과 화면은 계속 보여준다.
  }
}

/** 제보 화면에서 사용: 아직 유효한 visitToken 이 있으면 반환 */
export function getSavedVisit(cafeId) {
  try {
    const visit = JSON.parse(sessionStorage.getItem(VISIT_KEY) || 'null')
    if (!visit || (cafeId && String(visit.cafeId) !== String(cafeId))) return null
    if (new Date(visit.expiresAt).getTime() <= Date.now()) return null
    return visit
  } catch {
    return null
  }
}

export function clearSavedVisit() {
  try {
    sessionStorage.removeItem(VISIT_KEY)
  } catch {
    // ignore
  }
}

function mockResult(cafeId) {
  const now = Date.now()
  return {
    visitToken: `mock-${now}`,
    cafeId: cafeId ? String(cafeId) : '1',
    cafeName: '빈틈 카페 성수점',
    distanceMeters: 37,
    authenticatedAt: new Date(now).toISOString(),
    expiresAt: new Date(now + MOCK_TTL_SECONDS * 1000).toISOString(),
    remainingSeconds: MOCK_TTL_SECONDS,
  }
}

/**
 * Mock 에서 QR 값으로 상태를 바꿔볼 수 있다.
 *  - MOCK-INVALID  → 유효하지 않은 QR
 *  - MOCK-FAR      → 반경 밖
 *  - MOCK-COOLDOWN → 60분 제한
 *  - 그 외          → 성공
 */
async function mockAuthenticate({ qrToken }, cafeId) {
  await wait()
  const token = qrToken.toUpperCase()
  if (token === 'MOCK-INVALID') {
    throw new FieldAuthError(FieldAuthErrorType.INVALID_QR, '유효하지 않은 QR 코드입니다.')
  }
  if (token === 'MOCK-FAR') {
    throw new FieldAuthError(FieldAuthErrorType.OUT_OF_RANGE, '카페 반경 100m 안에서만 인증할 수 있습니다. (현재 약 240m)')
  }
  if (token === 'MOCK-COOLDOWN') {
    throw new FieldAuthError(FieldAuthErrorType.COOLDOWN, '같은 카페에는 60분 후에 다시 제보할 수 있습니다. (약 42분 남음)')
  }
  return mockResult(cafeId)
}

/** QR + 위치 인증. POST /api/field-auth/sessions */
export async function authenticateFieldVisit({ qrToken, latitude, longitude }, cafeId) {
  try {
    const result = fieldAuthMockMode
      ? await mockAuthenticate({ qrToken }, cafeId)
      : (await apiClient.post('/api/field-auth/sessions', { qrToken, latitude, longitude })).data?.data
    if (!result?.visitToken) throw new Error('인증 서버 응답 형식이 올바르지 않습니다.')
    saveVisit(result)
    return result
  } catch (error) {
    throw toFieldAuthError(error)
  }
}

/** 이 카페에 대해 아직 유효한 인증 조회. 없으면 null. GET /api/field-auth/sessions/current */
export async function getCurrentFieldAuth(cafeId) {
  if (!cafeId) return null
  if (fieldAuthMockMode) return getSavedVisit(cafeId)
  try {
    const response = await apiClient.get('/api/field-auth/sessions/current', { params: { cafeId } })
    const current = response.data?.data ?? null
    if (current?.visitToken) {
      // 기존 인증 조회에 성공해도 최신 visitToken 을 저장해 제보 화면에서 그대로 쓰게 한다
      saveVisit(current)
    } else if (getSavedVisit(cafeId)) {
      // 서버에 유효한 인증이 없으면(만료/사용/취소/카페 비활성) 저장된 값도 지운다
      clearSavedVisit()
    }
    return current
  } catch (error) {
    throw toFieldAuthError(error)
  }
}
