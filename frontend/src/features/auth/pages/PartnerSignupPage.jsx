import { useState } from 'react'
import { Navigate, useNavigate } from 'react-router'
import AuthLayout from '../components/AuthLayout'
import { AuthButton, AuthInput, PasswordInput, PasswordRequirements, SignupStepper } from '../components/AuthControls'
import { useAuth } from '../useAuth'
import { signup, mockMode, toAuthError } from '../services/authApi'
import { isBusinessNumberValid, isEmail, isPasswordValid, isPhoneValid, passwordRequirements } from '../utils/validation'

export default function PartnerSignupPage() {
  const navigate = useNavigate()
  const { memberType, terms, updateSignup, setCompletedSignup } = useAuth()
  const [form, setForm] = useState({
    businessNumber: '', businessName: '', representative: '', openingDate: '',
    storeName: '', address: '', detailAddress: '', storePhone: '', spaceType: '',
    totalSeats: '', outletSeats: '', email: '', password: '', passwordConfirm: '',
    managerName: '', phone: '',
  })
  const [file, setFile] = useState(null)
  const [partnerTerms, setPartnerTerms] = useState({ partner: false, data: false, privacy: false, marketing: false })
  const [errors, setErrors] = useState({})
  const [submitError, setSubmitError] = useState('')
  const [loading, setLoading] = useState(false)

  if (memberType !== 'partner') return <Navigate to="/signup/user" replace />
  if (!(terms.age && terms.service && terms.privacy && terms.location)) return <Navigate to="/signup" replace />

  const setField = (key, value) => setForm({ ...form, [key]: value })
  const partnerRequired = partnerTerms.partner && partnerTerms.data && partnerTerms.privacy
  const requirements = passwordRequirements(form.password)

  const handleSubmit = async (event) => {
    event.preventDefault()
    const next = {}
    if (!isBusinessNumberValid(form.businessNumber)) next.businessNumber = '사업자등록번호 형식을 확인해 주세요.'
    if (!form.businessName) next.businessName = '상호명을 입력해 주세요.'
    if (!form.representative) next.representative = '대표자명을 입력해 주세요.'
    if (!form.openingDate) next.openingDate = '개업일자를 선택해 주세요.'
    if (!file) next.file = '사업자등록증을 첨부해 주세요.'
    if (!form.storeName) next.storeName = '매장명을 입력해 주세요.'
    if (!form.address) next.address = '매장 주소를 입력해 주세요.'
    if (!form.storePhone) next.storePhone = '매장 대표 전화번호를 입력해 주세요.'
    if (!form.spaceType) next.spaceType = '공간 유형을 선택해 주세요.'
    if (!/^\d+$/.test(form.totalSeats) || Number(form.totalSeats) < 1) next.totalSeats = '총 좌석 수를 숫자로 입력해 주세요.'
    if (!/^\d+$/.test(form.outletSeats) || Number(form.outletSeats) > Number(form.totalSeats)) next.outletSeats = '콘센트 좌석 수가 총 좌석 수를 초과할 수 없습니다.'
    if (!isEmail(form.email)) next.email = '올바른 점주 이메일을 입력해 주세요.'
    if (!isPasswordValid(form.password)) next.password = '비밀번호 조건을 모두 충족해 주세요.'
    if (form.password !== form.passwordConfirm) next.passwordConfirm = '비밀번호가 일치하지 않습니다.'
    if (!form.managerName) next.managerName = '담당자명을 입력해 주세요.'
    if (!isPhoneValid(form.phone)) next.phone = '휴대폰 번호 형식을 확인해 주세요.'
    if (!partnerRequired) next.partnerTerms = '가맹점 필수 약관에 모두 동의해 주세요.'
    setErrors(next)
    setSubmitError('')
    if (Object.keys(next).length) return
    setLoading(true)
    try {
      const result = await signup({ ...form, memberType: 'partner' })
      setCompletedSignup({
        ...result,
        memberType: 'partner',
        email: form.email,
        nickname: form.managerName,
        storeName: form.storeName,
      })
      navigate('/signup/complete')
    } catch (error) {
      setSubmitError(toAuthError(error))
    } finally {
      setLoading(false)
    }
  }

  const handleFile = (event) => {
    const selected = event.target.files?.[0]
    if (!selected) return
    if (!/\.(pdf|jpe?g|png)$/i.test(selected.name)) {
      setErrors({ ...errors, file: 'PDF, JPG, PNG 파일만 첨부할 수 있습니다.' })
      setFile(null)
      return
    }
    if (selected.size > 10 * 1024 * 1024) {
      setErrors({ ...errors, file: '파일 크기는 최대 10MB까지 가능합니다.' })
      setFile(null)
      return
    }
    setErrors({ ...errors, file: '' })
    setFile(selected)
  }

  return (
    <AuthLayout wide>
      <SignupStepper step={2} memberType={memberType} />
      <section className="auth-card auth-card--signup">
        <div className="auth-page-heading">
          <h1>가맹점 / 점주 회원가입</h1>
          <p>매장 입점 심사에 필요한 정보를 입력해 주세요.</p>
        </div>
        <div className="auth-type-switch">
          <button type="button" onClick={() => { updateSignup('user', terms); navigate('/signup/user') }}>일반 회원</button>
          <button type="button" className="is-active">가맹점 · 점주 회원</button>
        </div>
        <form onSubmit={handleSubmit} noValidate>
          {submitError && <div className="auth-alert" role="alert">{submitError}</div>}
          {mockMode && <p className="auth-mock-note">국세청 인증·주소 검색·파일 업로드·입점 심사는 Mock/UI 상태입니다.</p>}

          <fieldset className="auth-section">
            <legend>SECTION 01. 사업자 인증 정보</legend>
            <div className="auth-grid">
              <div className="auth-inline-field">
                <AuthInput id="business-number" label="사업자등록번호" placeholder="000-00-00000" value={form.businessNumber} error={errors.businessNumber} onChange={(event) => setField('businessNumber', event.target.value)} />
                <AuthButton type="button" variant="secondary" onClick={() => setSubmitError('국세청 진위 확인 API는 아직 연결되지 않았습니다.')}>국세청 진위 확인</AuthButton>
              </div>
              <AuthInput id="business-name" label="상호명(법인명)" value={form.businessName} error={errors.businessName} onChange={(event) => setField('businessName', event.target.value)} />
              <AuthInput id="representative" label="대표자명" value={form.representative} error={errors.representative} onChange={(event) => setField('representative', event.target.value)} />
              <AuthInput id="opening-date" label="개업일자" type="date" value={form.openingDate} error={errors.openingDate} onChange={(event) => setField('openingDate', event.target.value)} />
              <div className="auth-field">
                <label htmlFor="business-file">사업자등록증 파일 첨부</label>
                <input className="auth-file-input" id="business-file" type="file" accept=".pdf,.jpg,.jpeg,.png" onChange={handleFile} aria-describedby="business-file-hint" />
                <p className="auth-field-hint" id="business-file-hint">PDF, JPG, PNG · 파일당 최대 10MB</p>
                {file && <p className="auth-success">선택됨: {file.name}</p>}
                {errors.file && <p className="auth-error">{errors.file}</p>}
              </div>
            </div>
          </fieldset>

          <fieldset className="auth-section">
            <legend>SECTION 02. 매장 기본 정보</legend>
            <div className="auth-grid">
              <div className="auth-inline-field">
                <AuthInput id="store-name" label="매장명" value={form.storeName} error={errors.storeName} onChange={(event) => setField('storeName', event.target.value)} />
                <AuthButton type="button" variant="secondary" onClick={() => setSubmitError('매장명 중복 확인 API는 아직 연결되지 않았습니다.')}>중복 확인</AuthButton>
              </div>
              <div className="auth-inline-field">
                <AuthInput id="store-address" label="매장 주소" value={form.address} error={errors.address} onChange={(event) => setField('address', event.target.value)} />
                <AuthButton type="button" variant="secondary" onClick={() => setSubmitError('주소 검색 API는 아직 연결되지 않았습니다.')}>주소 검색</AuthButton>
              </div>
              <AuthInput id="detail-address" label="상세 주소" value={form.detailAddress} onChange={(event) => setField('detailAddress', event.target.value)} />
              <AuthInput id="store-phone" label="매장 대표 전화번호" value={form.storePhone} error={errors.storePhone} onChange={(event) => setField('storePhone', event.target.value)} />
              <div className="auth-field">
                <label htmlFor="space-type">공간 유형 카테고리</label>
                <select id="space-type" value={form.spaceType} aria-invalid={Boolean(errors.spaceType)} onChange={(event) => setField('spaceType', event.target.value)}>
                  <option value="">선택해 주세요</option>
                  <option value="study">스터디 카페</option>
                  <option value="meeting">모임·회의 공간</option>
                  <option value="reading">힐링·독서 공간</option>
                  <option value="general">일반 카페</option>
                </select>
                {errors.spaceType && <p className="auth-error">{errors.spaceType}</p>}
              </div>
              <AuthInput id="total-seats" label="총 좌석 수" type="number" min="1" value={form.totalSeats} error={errors.totalSeats} onChange={(event) => setField('totalSeats', event.target.value)} />
              <AuthInput id="outlet-seats" label="콘센트 구비 좌석 수" type="number" min="0" value={form.outletSeats} error={errors.outletSeats} onChange={(event) => setField('outletSeats', event.target.value)} />
            </div>
          </fieldset>

          <fieldset className="auth-section">
            <legend>SECTION 03. 관리자 계정 정보</legend>
            <div className="auth-grid">
              <div className="auth-inline-field">
                <AuthInput id="partner-email" label="점주 이메일(로그인 ID)" type="email" autoComplete="email" value={form.email} error={errors.email} onChange={(event) => setField('email', event.target.value)} />
                <AuthButton type="button" variant="secondary" onClick={() => setSubmitError('이메일 중복 확인 API는 아직 연결되지 않았습니다.')}>중복 확인</AuthButton>
              </div>
              <PasswordInput id="partner-password" label="비밀번호" autoComplete="new-password" value={form.password} error={errors.password} onChange={(event) => setField('password', event.target.value)} />
              <PasswordRequirements requirements={requirements} />
              <PasswordInput id="partner-password-confirm" label="비밀번호 확인" autoComplete="new-password" value={form.passwordConfirm} error={errors.passwordConfirm} onChange={(event) => setField('passwordConfirm', event.target.value)} />
              <AuthInput id="manager-name" label="점주/담당자명" value={form.managerName} error={errors.managerName} onChange={(event) => setField('managerName', event.target.value)} />
              <div className="auth-inline-field">
                <AuthInput id="partner-phone" label="휴대폰 번호" type="tel" autoComplete="tel" inputMode="tel" value={form.phone} error={errors.phone} onChange={(event) => setField('phone', event.target.value)} />
                <AuthButton type="button" variant="secondary" onClick={() => setSubmitError('휴대폰 인증번호 발송은 아직 연결되지 않았습니다.')}>인증번호 발송</AuthButton>
              </div>
            </div>
          </fieldset>

          <fieldset className="auth-section">
            <legend>SECTION 04. 가맹점 파트너 약관 동의</legend>
            <label className="auth-check auth-check--all"><input type="checkbox" checked={Object.values(partnerTerms).every(Boolean)} onChange={(event) => setPartnerTerms(Object.fromEntries(Object.keys(partnerTerms).map((key) => [key, event.target.checked])))} /><span>전체 동의</span></label>
            {[
              ['partner', '가맹점 이용약관'],
              ['data', '매장 및 좌석 정보 데이터 수집·제공 동의'],
              ['privacy', '개인정보 및 사업자정보 수집·이용 동의'],
              ['marketing', '선택 마케팅 정보 및 정책 알림 수신 동의'],
            ].map(([key, label]) => (
              <label className="auth-check" key={key}>
                <input type="checkbox" checked={partnerTerms[key]} onChange={(event) => setPartnerTerms({ ...partnerTerms, [key]: event.target.checked })} />
                <span>{key === 'marketing' ? '선택' : '필수'}: {label}</span>
              </label>
            ))}
            {errors.partnerTerms && <p className="auth-error">{errors.partnerTerms}</p>}
          </fieldset>

          <p className="auth-required-note">입점 신청은 심사 후 승인되며, Mock 모드에서는 실제 신청이 접수되지 않습니다.</p>
          <AuthButton type="submit" disabled={loading}>{loading ? '신청 처리 중…' : '가맹점 입점 및 회원가입 신청하기'}</AuthButton>
        </form>
        <div className="auth-card__link"><button type="button" onClick={() => navigate('/admin/login')}>기존 가맹점 계정 로그인</button></div>
      </section>
    </AuthLayout>
  )
}
