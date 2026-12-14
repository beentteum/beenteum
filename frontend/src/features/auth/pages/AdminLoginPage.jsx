import { useState } from 'react'
import { useLocation, useNavigate } from 'react-router'
import AuthLayout from '../components/AuthLayout'
import { AuthButton, AuthInput, AuthTabs, PasswordInput } from '../components/AuthControls'
import { login, mockMode, toAuthError } from '../services/authApi'

export default function AdminLoginPage() {
  const navigate = useNavigate()
  const location = useLocation()
  const [form, setForm] = useState({ email: '', password: '' })
  const [errors, setErrors] = useState({})
  const [submitError, setSubmitError] = useState('')
  const [loading, setLoading] = useState(false)

  const submit = async (event) => {
    event.preventDefault()
    const nextErrors = {}
    if (!form.email.trim()) nextErrors.email = '가맹점 코드 또는 이메일을 입력해 주세요.'
    if (!form.password) nextErrors.password = '비밀번호를 입력해 주세요.'
    setErrors(nextErrors)
    setSubmitError('')
    if (Object.keys(nextErrors).length) return
    setLoading(true)
    try {
      const result = await login(form, true)
      if (result.user?.role !== 'ADMIN') {
        setSubmitError('USER 권한 계정은 관리자 페이지에 접속할 수 없습니다.')
      } else {
        const requested = location.state?.adminCafeReturnTo
        const target = typeof requested === 'string'
          && /^\/admin\/spaces(?:\/new|\/\d+(?:\/edit)?)?$/.test(requested)
          ? requested : '/admin/reports'
        navigate(target, { replace: true })
      }
    } catch (error) {
      setSubmitError(toAuthError(error))
    } finally {
      setLoading(false)
    }
  }

  return (
    <AuthLayout>
      <AuthTabs mode="admin" />
      <section className="auth-card auth-card--narrow">
        <div className="auth-admin-guide">
          <strong>가맹 점주 / 매장 관제 관리자</strong>
          <p>관리자 이메일로 로그인해 주세요.</p>
        </div>
        <form onSubmit={submit} noValidate>
          {submitError && <div className="auth-alert" role="alert">{submitError}</div>}
          {mockMode && <p className="auth-mock-note">개발용 Mock입니다. 관리자 권한은 백엔드에서 검증해야 합니다.</p>}
          <AuthInput id="admin-login" label="관리자 이메일" type="email" autoComplete="email"
            value={form.email} error={errors.email}
            onChange={(event) => setForm({ ...form, email: event.target.value })} />
          <PasswordInput id="admin-password" label="관리자 비밀번호" autoComplete="current-password"
            value={form.password} error={errors.password}
            onChange={(event) => setForm({ ...form, password: event.target.value })} />
          <AuthButton type="submit" disabled={loading}>{loading ? '로그인 중…' : '가맹점 관제 대시보드 로그인'}</AuthButton>
        </form>
        <p className="auth-legal">로그인 시 이용약관 및 개인정보처리방침에 동의하게 됩니다.</p>
      </section>
    </AuthLayout>
  )
}
