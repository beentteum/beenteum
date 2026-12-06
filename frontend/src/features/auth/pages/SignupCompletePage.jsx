import { useState } from 'react'
import { Link, Navigate, useNavigate } from 'react-router'
import AuthLayout from '../components/AuthLayout'
import { AuthButton, SignupStepper } from '../components/AuthControls'
import { useAuth } from '../useAuth'

export default function SignupCompletePage() {
  const navigate = useNavigate()
  const { signupResult } = useAuth()
  const [purposes, setPurposes] = useState([])
  const [resendNotice, setResendNotice] = useState('')

  if (!signupResult) return <Navigate to="/signup" replace />

  const togglePurpose = (purpose) => {
    setPurposes((current) =>
      current.includes(purpose) ? current.filter((item) => item !== purpose) : [...current, purpose])
  }

  const partner = signupResult.memberType === 'partner'
  const choices = ['공부 / 개인 집중석', '업무 / 비즈니스 미팅', '대화 / 친목 모임', '조용한 힐링 / 독서']

  return (
    <AuthLayout wide>
      <SignupStepper step={3} memberType={signupResult.memberType} />
      <section className="auth-card auth-card--signup">
        <div className="auth-complete">
          <div className="auth-complete__check" aria-hidden="true">✓</div>
          <h1>{partner ? '입점 신청이 접수되었습니다!' : '회원가입이 완료되었습니다!'}</h1>
          <p>{partner ? '가맹점 심사 후 승인 안내를 드립니다.' : '빈틈에 오신 것을 환영합니다.'}</p>
          {signupResult.mock && <p className="auth-mock-note">Mock 가입 완료 화면입니다. 실제 계정·포인트·이메일이 처리되지 않았습니다.</p>}
          <dl>
            <div><dt>가입 이메일</dt><dd>{signupResult.email}</dd></div>
            <div><dt>회원 유형</dt><dd>{partner ? '가맹점 / 점주 회원' : '일반 회원'}</dd></div>
            <div><dt>{partner ? '담당자명' : '닉네임'}</dt><dd>{signupResult.nickname}</dd></div>
            {signupResult.storeName && <div><dt>매장명</dt><dd>{signupResult.storeName}</dd></div>}
          </dl>
          {!partner && <div className="auth-point"><strong>웰컴 포인트 100P</strong><span>실제 지급은 백엔드 연동 후 적용됩니다.</span></div>}
        </div>

        {!partner && (
          <fieldset className="auth-purpose">
            <legend>주로 어떤 목적으로 카페를 이용하시나요?</legend>
            <p>복수 선택 가능</p>
            <div>
              {choices.map((choice) => (
                <button type="button" key={choice} className={purposes.includes(choice) ? 'is-active' : ''} aria-pressed={purposes.includes(choice)} onClick={() => togglePurpose(choice)}>
                  <span>{choice}</span>
                  {purposes.includes(choice) && <span className="auth-purpose-check" aria-label="선택됨">✓</span>}
                </button>
              ))}
            </div>
          </fieldset>
        )}

        <div className="auth-complete-actions">
          <AuthButton type="button" onClick={() => navigate('/cafes')}>지금 주변 빈자리 카페 탐색하기</AuthButton>
          {!partner && <button type="button" className="auth-button auth-button--secondary" onClick={() => navigate('/favorites')}>내 즐겨찾기 저장공간 설정하러 가기</button>}
        </div>
        <div className="auth-email-guide">
          <strong>{partner ? '입점 심사 안내' : '이메일 인증 안내'}</strong>
          <p>{partner ? '심사 결과는 등록된 이메일로 안내될 예정입니다. 실제 이메일 발송은 백엔드 연동 후 적용됩니다.' : '가입 이메일로 인증 안내를 받을 수 있습니다. Mock 모드에서는 이메일이 발송되지 않습니다.'}</p>
          <div>
            <button type="button" onClick={() => setResendNotice('이메일 재발송 기능은 아직 연결되지 않았습니다.')}>이메일 재발송</button>
            <Link to="/customer-center">고객센터</Link>
          </div>
          {resendNotice && <p className="auth-notice" role="status">{resendNotice}</p>}
        </div>
      </section>
    </AuthLayout>
  )
}
