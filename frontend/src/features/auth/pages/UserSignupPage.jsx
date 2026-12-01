import { useState } from 'react'
import { Navigate, useNavigate } from 'react-router'
import AuthLayout from '../components/AuthLayout'
import { AuthButton, AuthInput, PasswordInput, PasswordRequirements, SignupStepper } from '../components/AuthControls'
import SocialLoginButtons from '../components/SocialLoginButtons'
import { useAuth } from '../useAuth'
import {
  checkEmailAvailability,
  checkNicknameAvailability,
  signup,
  mockMode,
  toAuthError,
} from '../services/authApi'
import { isEmail, isNicknameValid, isPasswordValid, isPhoneValid, passwordRequirements } from '../utils/validation'

const consentCodes = ['age', 'service', 'privacy', 'location', 'marketing', 'notification', 'thirdParty', 'push', 'sms']

export default function UserSignupPage() {
  const navigate = useNavigate()
  const { memberType, terms, updateSignup, setCompletedSignup } = useAuth()
  const [form, setForm] = useState({ email: '', password: '', passwordConfirm: '', nickname: '', phone: '' })
  const [errors, setErrors] = useState({})
  const [submitError, setSubmitError] = useState('')
  const [loading, setLoading] = useState(false)
  const [emailChecked, setEmailChecked] = useState(false)
  const [nicknameChecked, setNicknameChecked] = useState(false)
  const [emailChecking, setEmailChecking] = useState(false)
  const [nicknameChecking, setNicknameChecking] = useState(false)
  const [emailStatus, setEmailStatus] = useState('')
  const [nicknameStatus, setNicknameStatus] = useState('')

  if (memberType !== 'user') return <Navigate to="/signup/partner" replace />
  const requiredTerms = terms.age && terms.service && terms.privacy && terms.location
  const requirements = passwordRequirements(form.password)

  const submit = async (event) => {
    event.preventDefault()
    const next = {}
    if (!requiredTerms) {
      navigate('/signup')
      return
    }
    if (!isEmail(form.email)) next.email = '올바른 이메일 주소를 입력해 주세요.'
    if (!emailChecked) next.email = '이메일 중복 확인을 해주세요.'
    if (!isPasswordValid(form.password)) next.password = '비밀번호 조건을 모두 충족해 주세요.'
    if (form.password !== form.passwordConfirm) next.passwordConfirm = '비밀번호가 일치하지 않습니다.'
    if (!isNicknameValid(form.nickname)) next.nickname = '한글 또는 영문 2~10자로 입력해 주세요.'
    if (!nicknameChecked) next.nickname = '닉네임 중복 확인을 해주세요.'
    if (!isPhoneValid(form.phone)) next.phone = '휴대폰 번호 형식을 확인해 주세요.'
    setErrors(next)
    setSubmitError('')
    if (Object.keys(next).length) return
    setLoading(true)
    try {
      const result = await signup({
        ...form,
        memberType: 'user',
        consents: consentCodes.map((code) => ({
          code,
          version: '1.0',
          accepted: Boolean(terms[code]),
        })),
      })
      setCompletedSignup({ ...result, memberType: 'user', nickname: form.nickname, email: form.email })
      navigate('/signup/complete')
    } catch (error) {
      setSubmitError(toAuthError(error))
    } finally {
      setLoading(false)
    }
  }

  const setField = (key, value) => {
    setForm({ ...form, [key]: value })
    if (key === 'email') {
      setEmailChecked(false)
      setEmailStatus('')
    }
    if (key === 'nickname') {
      setNicknameChecked(false)
      setNicknameStatus('')
    }
  }

  const verifyEmail = async () => {
    if (!isEmail(form.email)) {
      setErrors((previous) => ({ ...previous, email: '올바른 이메일 주소를 입력해 주세요.' }))
      setEmailChecked(false)
      setEmailStatus('')
      return
    }
    setEmailChecking(true)
    setErrors((previous) => ({ ...previous, email: '' }))
    try {
      const result = await checkEmailAvailability(form.email)
      setEmailChecked(result.available)
      setErrors((previous) => ({
        ...previous,
        email: result.available ? '' : '이미 사용 중인 이메일입니다.',
      }))
      setEmailStatus(result.available
        ? (result.mock ? '개발용 Mock: 이메일 사용 가능으로 표시했습니다.' : '사용할 수 있는 이메일입니다.')
        : '이미 가입된 이메일입니다.')
    } catch (error) {
      setEmailChecked(false)
      setEmailStatus('')
      setErrors((previous) => ({ ...previous, email: toAuthError(error) }))
    } finally {
      setEmailChecking(false)
    }
  }

  const verifyNickname = async () => {
    if (!isNicknameValid(form.nickname)) {
      setErrors((previous) => ({ ...previous, nickname: '한글 또는 영문 2~10자로 입력해 주세요.' }))
      setNicknameChecked(false)
      setNicknameStatus('')
      return
    }
    setNicknameChecking(true)
    setErrors((previous) => ({ ...previous, nickname: '' }))
    try {
      const result = await checkNicknameAvailability(form.nickname)
      setNicknameChecked(result.available)
      setErrors((previous) => ({
        ...previous,
        nickname: result.available ? '' : '이미 사용 중인 닉네임입니다.',
      }))
      setNicknameStatus(result.available
        ? (result.mock ? '개발용 Mock: 닉네임 사용 가능으로 표시했습니다.' : '사용할 수 있는 닉네임입니다.')
        : '이미 사용 중인 닉네임입니다.')
    } catch (error) {
      setNicknameChecked(false)
      setNicknameStatus('')
      setErrors((previous) => ({ ...previous, nickname: toAuthError(error) }))
    } finally {
      setNicknameChecking(false)
    }
  }

  return (
    <AuthLayout wide>
      <SignupStepper step={2} memberType={memberType} />
      <section className="auth-card auth-card--signup">
        <div className="auth-page-heading">
          <h1>일반 회원가입</h1>
          <p>빈틈을 이용할 기본 정보를 입력해 주세요.</p>
        </div>
        <div className="auth-type-switch">
          <button type="button" className="is-active">일반 회원</button>
          <button type="button" onClick={() => { updateSignup('partner', terms); navigate('/signup/partner') }}>가맹점 · 점주 회원</button>
        </div>
        <SocialLoginButtons mode="signup" providers={['kakao', 'google']} />
        <div className="auth-divider"><span>이메일 회원가입</span></div>
        <form onSubmit={submit} noValidate>
          {submitError && <div className="auth-alert" role="alert">{submitError}</div>}
          {mockMode && <p className="auth-mock-note">중복 확인·회원가입은 개발용 Mock입니다. 실제 계정이 생성되지 않습니다.</p>}
          <section className="auth-form-group" aria-labelledby="account-group-heading">
            <h2 id="account-group-heading">계정 정보</h2>
            <p>로그인에 사용할 이메일과 비밀번호를 입력해 주세요.</p>
            <div className="auth-inline-field">
              <AuthInput id="signup-email" label="이메일 주소" type="email" autoComplete="email" value={form.email} error={errors.email} disabled={emailChecking}
                onChange={(event) => setField('email', event.target.value)} />
              <AuthButton type="button" variant="secondary" disabled={emailChecking} onClick={verifyEmail}>
                {emailChecking ? '확인 중…' : '중복 확인'}
              </AuthButton>
            </div>
            {emailChecked && <p className="auth-field-status" role="status">{emailStatus}</p>}
            <PasswordInput id="signup-password" label="비밀번호" autoComplete="new-password" value={form.password} error={errors.password}
              onChange={(event) => setField('password', event.target.value)} />
            <PasswordRequirements requirements={requirements} />
            <PasswordInput id="signup-password-confirm" label="비밀번호 확인" autoComplete="new-password" value={form.passwordConfirm} error={errors.passwordConfirm}
              onChange={(event) => setField('passwordConfirm', event.target.value)} />
            {form.passwordConfirm && (
              <p className={form.password === form.passwordConfirm ? 'auth-success' : 'auth-error'} role="status">
                {form.password === form.passwordConfirm ? '✓ 비밀번호가 일치합니다.' : '비밀번호가 일치하지 않습니다.'}
              </p>
            )}
          </section>
          <section className="auth-form-group" aria-labelledby="profile-group-heading">
            <h2 id="profile-group-heading">프로필 정보</h2>
            <p>서비스에서 사용할 닉네임을 정해 주세요.</p>
            <div className="auth-inline-field">
            <AuthInput id="signup-nickname" label="닉네임(활동명)" autoComplete="nickname" value={form.nickname} error={errors.nickname} disabled={nicknameChecking}
              onChange={(event) => setField('nickname', event.target.value)} />
            <AuthButton type="button" variant="secondary" disabled={nicknameChecking} onClick={verifyNickname}>
              {nicknameChecking ? '확인 중…' : '중복 확인'}
            </AuthButton>
            </div>
            {nicknameChecked && <p className="auth-field-status" role="status">{nicknameStatus}</p>}
          </section>
          <section className="auth-form-group" aria-labelledby="verification-group-heading">
            <h2 id="verification-group-heading">본인 확인</h2>
            <p>휴대폰 인증은 현재 연결되지 않아 번호 형식만 확인합니다.</p>
            <div className="auth-inline-field">
            <AuthInput id="signup-phone" label="휴대폰 번호" type="tel" autoComplete="tel" inputMode="tel" placeholder="010-0000-0000" value={form.phone} error={errors.phone}
              onChange={(event) => setField('phone', event.target.value)} />
            <AuthButton type="button" variant="secondary" onClick={() => setSubmitError('휴대폰 인증번호 발송은 아직 연결되지 않았습니다.')}>인증번호 발송</AuthButton>
            </div>
          </section>
          <section className="auth-form-group auth-form-group--terms" aria-labelledby="signup-terms-heading">
            <h2 id="signup-terms-heading">약관 동의</h2>
            <p>앞 단계에서 선택한 동의 상태가 유지됩니다.</p>
            <div className="auth-signup-terms">
              <strong>필수 약관</strong>
              <p>{terms.service && terms.privacy && terms.location ? '필수 약관 3개에 동의했습니다.' : '필수 약관 동의가 필요합니다.'}</p>
              {terms.marketing && <p>선택: 마케팅 정보 수신에 동의했습니다.</p>}
            </div>
          </section>
          <AuthButton type="submit" disabled={loading}>{loading ? '가입 처리 중…' : '회원가입 완료하기'} <small>+100P</small></AuthButton>
        </form>
        <div className="auth-card__link"><button type="button" onClick={() => navigate('/login')}>로그인 화면으로 이동</button></div>
      </section>
    </AuthLayout>
  )
}
