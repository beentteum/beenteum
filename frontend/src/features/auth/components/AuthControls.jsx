import { useState } from 'react'
import { Link } from 'react-router'

export function AuthTabs({ mode = 'login' }) {
  return (
    <nav className="auth-tabs" aria-label="로그인 유형">
      <Link className={mode === 'login' ? 'is-active' : ''} aria-current={mode === 'login' ? 'page' : undefined} to="/login">일반 로그인</Link>
      <Link className={mode === 'admin' ? 'is-active' : ''} aria-current={mode === 'admin' ? 'page' : undefined} to="/admin/login">관리자 로그인</Link>
    </nav>
  )
}

export function AuthInput({ id, label, error, className = '', ...props }) {
  return (
    <div className={`auth-field ${className}`}>
      <label htmlFor={id}>{label}</label>
      <input id={id} aria-invalid={Boolean(error)} aria-describedby={error ? `${id}-error` : props['aria-describedby']} {...props} />
      {error && <p className="auth-error" id={`${id}-error`}>{error}</p>}
    </div>
  )
}

export function PasswordInput({ id, label, error, ...props }) {
  const [visible, setVisible] = useState(false)
  return (
    <div className="auth-field">
      <label htmlFor={id}>{label}</label>
      <div className="auth-password">
        <input id={id} type={visible ? 'text' : 'password'} aria-invalid={Boolean(error)} aria-describedby={error ? `${id}-error` : undefined} {...props} />
        <button type="button" onClick={() => setVisible((value) => !value)} aria-label={visible ? '비밀번호 숨기기' : '비밀번호 표시'}>
          {visible ? '숨기기' : '표시'}
        </button>
      </div>
      {error && <p className="auth-error" id={`${id}-error`}>{error}</p>}
    </div>
  )
}

export function AuthButton({ children, variant = 'primary', ...props }) {
  return <button className={`auth-button auth-button--${variant}`} {...props}>{children}</button>
}

export function PasswordRequirements({ requirements }) {
  const items = [
    ['length', '8자 이상 16자 이하'],
    ['case', '영문 대문자 및 소문자 포함'],
    ['number', '숫자 1개 이상 포함'],
    ['special', '특수문자 포함'],
  ]
  return (
    <ul className="auth-password-checks" aria-label="비밀번호 조건">
      {items.map(([key, label]) => (
        <li key={key} className={requirements[key] ? 'is-met' : ''}>
          <span aria-hidden="true">{requirements[key] ? '✓' : '○'}</span>{label}
        </li>
      ))}
    </ul>
  )
}

export function SignupStepper({ step, memberType }) {
  const labels = ['약관 동의', '기본정보 입력', '가입 완료']
  return (
    <ol className="auth-stepper" aria-label="회원가입 진행 단계">
      {labels.map((label, index) => {
        const number = index + 1
        const status = number < step ? 'is-complete' : number === step ? 'is-active' : ''
        return (
          <li key={label} className={status}>
            <span>{number < step ? '✓' : `STEP ${String(number).padStart(2, '0')}`}</span>
            <strong>{memberType === 'partner' && number === 2 ? '가맹점 정보 입력' : label}</strong>
          </li>
        )
      })}
    </ol>
  )
}
