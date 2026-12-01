const AUTH_SESSION_KEY = 'beenteum-auth-session'

function getStorage() {
  return typeof window === 'undefined' ? null : window.sessionStorage
}

function readAuthSession() {
  const storage = getStorage()
  if (!storage) return null

  const serialized = storage.getItem(AUTH_SESSION_KEY)
  if (!serialized) return null

  try {
    const session = JSON.parse(serialized)
    if (typeof session?.accessToken === 'string' && session.accessToken) return session
    storage.removeItem(AUTH_SESSION_KEY)
    return null
  } catch (error) {
    if (!(error instanceof SyntaxError)) throw error
    storage.removeItem(AUTH_SESSION_KEY)
    return null
  }
}

export function getAccessToken() {
  return readAuthSession()?.accessToken ?? null
}

export function saveAuthSession(session) {
  if (typeof session?.accessToken !== 'string' || !session.accessToken) {
    throw new Error('인증 서버가 유효한 access token을 반환하지 않았습니다.')
  }

  const storage = getStorage()
  if (!storage) throw new Error('인증 세션을 저장할 수 없습니다.')

  storage.setItem(AUTH_SESSION_KEY, JSON.stringify({
    accessToken: session.accessToken,
    tokenType: session.tokenType,
    expiresIn: session.expiresIn,
    user: session.user,
  }))
}

export function clearAuthSession() {
  getStorage()?.removeItem(AUTH_SESSION_KEY)
}

export function getStoredAuthSession() {
  return readAuthSession()
}
