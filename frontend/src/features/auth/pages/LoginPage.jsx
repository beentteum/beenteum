import { useState } from 'react'
import { useNavigate } from 'react-router'
import AuthLayout from '../components/AuthLayout'
import { AuthButton, AuthInput, AuthTabs, PasswordInput } from '../components/AuthControls'
import SocialLoginButtons from '../components/SocialLoginButtons'
import { login, mockMode, toAuthError } from '../services/authApi'
import { isEmail } from '../utils/validation'

export default function LoginPage() {
  const navigate = useNavigate()
  const [form, setForm] = useState({ email: '', password: '' })
  const [errors, setErrors] = useState({})
  const [submitError, setSubmitError] = useState('')
  const [loading, setLoading] = useState(false)

  const submit = async (event) => {
    event.preventDefault()
    const nextErrors = {}
    if (!isEmail(form.email)) nextErrors.email = '올바른 이메일 주소를 입력해 주세요.'
    if (!form.password) nextErrors.password = '비밀번호를 입력해 주세요.'
    setErrors(nextErrors)
    setSubmitError('')
    if (Object.keys(nextErrors).length) return
    setLoading(true)
    try {
      await login(form)
      navigate('/')
    } catch (error) {
      setSubmitError(error.status ? error.message : toAuthError(error))
    } finally {
      setLoading(false)
    }
  }

  return (
    <AuthLayout>
      <AuthTabs mode="login" />
      <section className="auth-card auth-card--narrow">
        <form onSubmit={submit} noValidate>
          {submitError && <div className="auth-alert" role="alert">{submitError}</div>}
          {mockMode && <p className="auth-mock-note">개발용 Mock 로그인입니다. 실제 인증은 연결되지 않았습니다.</p>}
          <AuthInput id="login-email" label="이메일 주소" type="email" autoComplete="email"
            value={form.email} error={errors.email}
            onChange={(event) => setForm({ ...form, email: event.target.value })} />
          <PasswordInput id="login-password" label="비밀번호" autoComplete="current-password"
            value={form.password} error={errors.password}
            onChange={(event) => setForm({ ...form, password: event.target.value })} />
          <AuthButton type="submit" disabled={loading}>{loading ? '로그인 중…' : '로그인'}</AuthButton>
        </form>
        <div className="auth-divider"><span>간편 로그인</span></div>
        <SocialLoginButtons />
        <p className="auth-legal">로그인 시 이용약관 및 개인정보처리방침에 동의하게 됩니다.</p>
      </section>
      <section className="auth-signup-promo" aria-labelledby="signup-promo-title">
        <svg className="auth-signup-promo__icon" viewBox="0 0 24 24" fill="none" aria-hidden="true">
          <path d="M4 10h16v11H4zM3 6h18v4H3zM12 6v15" stroke="currentColor" strokeWidth="1.7" strokeLinejoin="round" />
          <path d="M12 6H8.5a2 2 0 1 1 2-2c0 1.1 1.5 2 1.5 2Zm0 0h3.5a2 2 0 1 0-2-2c0 1.1-1.5 2-1.5 2Z" stroke="currentColor" strokeWidth="1.7" strokeLinejoin="round" />
        </svg>
        <div className="auth-signup-promo__copy">
          <h2 id="signup-promo-title">빈틈이 처음이신가요?</h2>
          <p>신규 회원가입 시 100P를 드려요.</p>
        </div>
        <button className="auth-signup-promo__button" type="button" onClick={() => navigate('/signup')}>
          회원가입하기
          <svg viewBox="0 0 20 20" fill="none" aria-hidden="true">
            <path d="M4 10h11m-4-4 4 4-4 4" stroke="currentColor" strokeWidth="1.7" strokeLinecap="round" strokeLinejoin="round" />
          </svg>
        </button>
      </section>
    </AuthLayout>
  )
}
