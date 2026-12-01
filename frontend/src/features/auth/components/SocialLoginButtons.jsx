import { useState } from 'react'
import { beginSocialLogin } from '../services/authApi'

function SocialIcon({ provider }) {
  if (provider === 'google') {
    return (
      <svg className="auth-social__icon" viewBox="0 0 48 48" aria-hidden="true">
        <path fill="#4285F4" d="M43.6 24.5c0-1.4-.1-2.8-.4-4.1H24v7.8h11a9.4 9.4 0 0 1-4.1 6.2v5.1h6.6c3.9-3.6 6.1-8.8 6.1-15z" />
        <path fill="#34A853" d="M24 44c5.5 0 10.1-1.8 13.5-4.8l-6.6-5.1c-1.8 1.2-4 1.9-6.9 1.9-5.3 0-9.8-3.6-11.4-8.4H5.8v5.3A20 20 0 0 0 24 44z" />
        <path fill="#FBBC05" d="M12.6 27.6a12 12 0 0 1 0-7.2v-5.3H5.8a20 20 0 0 0 0 17.8z" />
        <path fill="#EA4335" d="M24 12c3 0 5.7 1 7.8 3.1l5.8-5.8A19.4 19.4 0 0 0 24 4 20 20 0 0 0 5.8 15.1l6.8 5.3C14.2 15.6 18.7 12 24 12z" />
      </svg>
    )
  }

  return (
    <svg className="auth-social__icon auth-social__icon--kakao" viewBox="0 0 40 40" aria-hidden="true">
      <path d="M20 5C10.6 5 3 11 3 18.4c0 4.7 3.1 8.8 7.8 11.1l-1.6 6.1c-.2.7.6 1.2 1.2.8l7.2-4.8 2.4.2c9.4 0 17-6 17-13.4S29.4 5 20 5Z" fill="currentColor" />
      <path d="M12.2 15.4h15.6v3.1h-6v8.1h-3.6v-8.1h-6z" fill="#FFFFFF" />
    </svg>
  )
}

const providerNames = {
  kakao: '카카오',
  google: 'Google',
}

export default function SocialLoginButtons({ mode = 'login', providers = ['google', 'kakao'] }) {
  const [loadingProvider, setLoadingProvider] = useState('')
  const [notice, setNotice] = useState(null)
  const isSignup = mode === 'signup'

  const startLogin = async (provider) => {
    if (loadingProvider) return
    setLoadingProvider(provider)
    setNotice(null)
    try {
      const result = await beginSocialLogin(provider)
      if (result.status !== 'redirecting') {
        setNotice({ message: result.message, type: result.status === 'mock' ? 'status' : 'alert' })
      }
    } catch {
      setNotice({ message: '소셜 로그인 요청을 시작하지 못했습니다. 다시 시도해 주세요.', type: 'alert' })
    } finally {
      setLoadingProvider('')
    }
  }

  return (
    <div className={`auth-social-list${isSignup ? ' auth-social-list--signup' : ''}`} aria-busy={Boolean(loadingProvider)}>
      {providers.map((provider) => (
        <button
          className={`auth-social auth-social--${provider}`}
          type="button"
          key={provider}
          disabled={Boolean(loadingProvider)}
          onClick={() => startLogin(provider)}
        >
          <SocialIcon provider={provider} />
          <span>
            {loadingProvider === provider
              ? `${providerNames[provider]} 연결 중…`
              : isSignup ? `${providerNames[provider]} 간편 회원가입` : `${providerNames[provider]}로 로그인`}
          </span>
        </button>
      ))}
      {notice && <p className={`auth-social-status auth-social-status--${notice.type}`} role={notice.type}>{notice.message}</p>}
    </div>
  )
}
