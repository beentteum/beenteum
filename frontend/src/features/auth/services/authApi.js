import { apiClient } from '../../../shared/api/client'
import { saveAuthSession } from '../../../shared/api/tokenStorage'

export const mockMode = import.meta.env.DEV
  && import.meta.env.VITE_AUTH_API_ENABLED !== 'true'
export const socialAuthMockMode = import.meta.env.DEV
  && import.meta.env.VITE_SOCIAL_AUTH_MOCK === 'true'

const wait = (ms = 450) => new Promise((resolve) => setTimeout(resolve, ms))

function getResponseData(response) {
  const data = response?.data?.data
  if (!data || typeof data !== 'object') {
    throw new Error('인증 서버 응답 형식이 올바르지 않습니다.')
  }
  return data
}

export function toAuthError(error) {
  if (error?.response) {
    const data = error.response.data || {}
    if (error.response.status === 401) return data.detail || '이메일 또는 비밀번호를 확인해 주세요.'
    if (error.response.status === 403) return data.detail || '관리자 권한이 필요한 계정입니다.'
    if (error.response.status === 409) return data.detail || '이미 사용 중인 정보가 있습니다.'
    if (error.response.status === 400) return data.detail || '입력한 정보를 다시 확인해 주세요.'
    if (error.response.status === 503) return '서비스를 잠시 사용할 수 없습니다.'
    if (error.response.status === 500) return '일시적인 서버 오류가 발생했습니다.'
  }
  if (error?.code === 'ERR_NETWORK') return '서버에 연결할 수 없습니다.'
  if (error instanceof Error && error.message) return error.message
  return '요청을 처리하지 못했습니다.'
}

export async function login(payload, admin = false) {
  if (mockMode) {
    await wait()
    if (!payload.email || !payload.password) throw new Error('입력값이 필요합니다.')
    if (admin && payload.email !== 'admin@beenteum.test') {
      const error = new Error('관리자 권한이 없는 계정입니다.')
      error.status = 403
      throw error
    }
    return {
      accessToken: null,
      user: {
        email: payload.email,
        role: admin ? 'ADMIN' : 'USER',
      },
      mock: true,
    }
  }

  const response = await apiClient.post(admin ? '/api/auth/admin/login' : '/api/auth/login', {
    email: payload.email,
    password: payload.password,
  })
  const result = getResponseData(response)
  const validRole = admin
    ? result.user?.role === 'ADMIN'
    : ['USER', 'ADMIN'].includes(result.user?.role)
  if (!result.accessToken || !validRole) {
    throw new Error('인증 서버 응답에 토큰 또는 사용자 권한이 없습니다.')
  }
  saveAuthSession(result)
  return result
}

export async function signup(payload) {
  if (mockMode) {
    await wait()
    return {
      email: payload.email,
      nickname: payload.nickname,
      memberType: payload.memberType,
      mock: true,
    }
  }

  if (payload.memberType === 'partner') {
    throw new Error('가맹점 회원가입 API는 아직 연결되지 않았습니다.')
  }

  const response = await apiClient.post('/api/auth/signup', {
    email: payload.email,
    password: payload.password,
    nickname: payload.nickname,
    phoneNumber: payload.phoneNumber ?? payload.phone,
    consents: payload.consents,
  })
  return getResponseData(response)
}

async function checkAvailability(path, params) {
  if (mockMode) {
    await wait()
    return { available: true, mock: true }
  }

  const response = await apiClient.get(path, { params })
  const result = getResponseData(response)
  if (typeof result.available !== 'boolean') {
    throw new Error('중복 확인 응답 형식이 올바르지 않습니다.')
  }
  return result
}

export function checkEmailAvailability(email) {
  return checkAvailability('/api/auth/email-availability', { email })
}

export function checkNicknameAvailability(nickname) {
  return checkAvailability('/api/auth/nickname-availability', { nickname })
}

export async function getCurrentUser() {
  const response = await apiClient.get('/api/auth/me')
  return getResponseData(response)
}

export async function beginSocialLogin(provider) {
  if (!['kakao', 'google'].includes(provider)) {
    return { status: 'error', message: '지원하지 않는 소셜 로그인입니다.' }
  }

  if (socialAuthMockMode) {
    await wait()
    return {
      status: 'mock',
      message: `${provider === 'kakao' ? '카카오' : 'Google'} 소셜 인증 시작을 Mock으로 확인했습니다. 실제 인증이나 로그인이 진행되지는 않았습니다.`,
    }
  }

  if (import.meta.env.VITE_AUTH_API_ENABLED !== 'true') {
    return {
      status: 'unavailable',
      message: '소셜 로그인 백엔드가 아직 연결되지 않았습니다. 잠시 후 다시 시도해 주세요.',
    }
  }

  const configuredUrl = provider === 'kakao'
    ? import.meta.env.VITE_KAKAO_AUTH_START_URL
    : import.meta.env.VITE_GOOGLE_AUTH_START_URL

  if (!configuredUrl) {
    return {
      status: 'unavailable',
      message: '소셜 로그인 주소 설정이 필요합니다. 백엔드 OAuth 연동 상태를 확인해 주세요.',
    }
  }

  try {
    const url = new URL(configuredUrl, import.meta.env.VITE_API_BASE_URL || window.location.origin)
    const isLocalHost = ['localhost', '127.0.0.1', '[::1]'].includes(url.hostname)
    if (!['https:', 'http:'].includes(url.protocol) || (url.protocol === 'http:' && !isLocalHost)) {
      return {
        status: 'error',
        message: '소셜 로그인 주소는 HTTPS를 사용해야 합니다.',
      }
    }

    // TODO(auth-backend): server-owned OAuth state, provider callback, and one-time code exchange contract.
    window.location.assign(url.href)
    return { status: 'redirecting' }
  } catch {
    return {
      status: 'error',
      message: '소셜 로그인 주소 설정을 확인해 주세요.',
    }
  }
}
