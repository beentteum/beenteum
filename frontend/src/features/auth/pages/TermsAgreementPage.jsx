import { useNavigate } from 'react-router'
import AuthLayout from '../components/AuthLayout'
import { AuthButton, SignupStepper } from '../components/AuthControls'
import { useAuth } from '../useAuth'

const agreementItems = [
  ['age', '만 14세 이상 이용자 확인', true],
  ['service', '빈틈 서비스 이용약관 동의', true],
  ['privacy', '개인정보 수집 및 이용 동의', true],
  ['location', '위치기반 서비스 이용약관 동의', true],
  ['marketing', '마케팅 목적 개인정보 수집 및 활용 동의', false],
  ['notification', '이벤트 및 맞춤 혜택 알림 채널 수신', false],
  ['thirdParty', '개인정보 제3자 제공 동의', false],
]

export default function TermsAgreementPage() {
  const navigate = useNavigate()
  const { memberType, terms, updateSignup } = useAuth()

  const setTerm = (key, checked) => updateSignup(memberType, { ...terms, [key]: checked })
  const requiredDone = agreementItems.filter(([, , required]) => required).every(([key]) => terms[key])
  const allDone = agreementItems.every(([key]) => terms[key])

  const toggleAll = (checked) => {
    const next = { ...terms }
    agreementItems.forEach(([key]) => { next[key] = checked })
    updateSignup(memberType, next)
  }

  return (
    <AuthLayout wide>
      <SignupStepper step={1} memberType={memberType} />
      <section className="auth-card auth-card--signup">
        <div className="auth-page-heading">
          <h1>회원가입</h1>
          <p>아래 약관을 확인하고 서비스 이용에 동의해 주세요.</p>
        </div>
        <fieldset className="auth-member-type">
          <legend>회원 유형</legend>
          <button type="button" className={memberType === 'user' ? 'is-active' : ''} onClick={() => updateSignup('user', terms)}>
            <strong>일반 회원</strong><span>예약 및 이용</span>
          </button>
          <button type="button" className={memberType === 'partner' ? 'is-active' : ''} onClick={() => updateSignup('partner', terms)}>
            <strong>가맹점 / 점주 회원</strong><span>매장 입점 및 관제</span>
          </button>
        </fieldset>

        <div className="auth-terms">
          <label className="auth-check auth-check--all">
            <input type="checkbox" checked={allDone} onChange={(event) => toggleAll(event.target.checked)} />
            <span>전체 동의</span>
          </label>
          {agreementItems.map(([key, label, required]) => (
            <div className="auth-term-row" key={key}>
              <label className="auth-check">
                <input type="checkbox" checked={Boolean(terms[key])} onChange={(event) => setTerm(key, event.target.checked)} />
                <span>{required ? '필수' : '선택'}: {label}</span>
              </label>
              <details>
                <summary>내용 보기</summary>
                <p>이 내용은 임시 안내 문구입니다. 확정된 약관 전문과 법적 고지가 준비되면 교체됩니다.</p>
              </details>
            </div>
          ))}
          <div className="auth-channel">
            <strong>알림 채널 선택</strong>
            <label className="auth-check"><input type="checkbox" checked={terms.push} onChange={(event) => setTerm('push', event.target.checked)} /><span>앱 푸시</span></label>
            <label className="auth-check"><input type="checkbox" checked={terms.sms} onChange={(event) => setTerm('sms', event.target.checked)} /><span>문자메시지(SMS)</span></label>
          </div>
        </div>
        <p className="auth-required-note">필수 약관 4개에 모두 동의해야 다음 단계로 이동할 수 있습니다.</p>
        <AuthButton type="button" disabled={!requiredDone} onClick={() => navigate(memberType === 'partner' ? '/signup/partner' : '/signup/user')}>
          다음 단계로
        </AuthButton>
        <div className="auth-card__link"><button type="button" onClick={() => navigate('/login')}>로그인 화면으로 돌아가기</button></div>
      </section>
    </AuthLayout>
  )
}
