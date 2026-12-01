import { Link } from 'react-router'

export default function AuthLayout({ children, wide = false }) {
  return (
    <div className="auth-page">
      <main className={`auth-shell${wide ? ' auth-shell--wide' : ''}`}>
        <header className="auth-brand">
          <Link to="/" className="auth-brand__mark" aria-label="빈틈 홈">
            <span>빈틈</span>
          </Link>
          <p>내 목적에 딱 맞는 공간 상태를 실시간으로 예측하고 탐색하세요</p>
        </header>
        {children}
        <footer className="auth-footer">
          <Link to="/" className="auth-footer__later">나중에 로그인하기</Link>
          <Link to="/" className="auth-footer__browse">비회원으로 카페 둘러보기</Link>
          <small>Copyright © 2026 BEENTEUM. All rights reserved.</small>
        </footer>
      </main>
    </div>
  )
}
