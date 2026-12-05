import { BrowserRouter, Navigate, Route, Routes } from 'react-router'
import './App.css'
import './features/auth/styles/auth.css'
import { AuthProvider } from './features/auth/AuthContext'
import LoginPage from './features/auth/pages/LoginPage'
import AdminLoginPage from './features/auth/pages/AdminLoginPage'
import TermsAgreementPage from './features/auth/pages/TermsAgreementPage'
import UserSignupPage from './features/auth/pages/UserSignupPage'
import PartnerSignupPage from './features/auth/pages/PartnerSignupPage'
import SignupCompletePage from './features/auth/pages/SignupCompletePage'
import QrAuthPage from './features/fieldauth/pages/QrAuthPage'

function HomePage() {
  return (
    <main className="auth-placeholder-page">
      <h1>빈틈</h1>
      <p>카페 혼잡도 정보 서비스</p>
      <p>샘플 카페 · 여유</p>
      <a href="/login">로그인 화면으로</a>
    </main>
  )
}

export default function App() {
  return (
    <AuthProvider>
      <BrowserRouter>
        <Routes>
          <Route path="/" element={<HomePage />} />
          <Route path="/login" element={<LoginPage />} />
          <Route path="/admin/login" element={<AdminLoginPage />} />
          <Route path="/signup" element={<TermsAgreementPage />} />
          <Route path="/signup/user" element={<UserSignupPage />} />
          <Route path="/signup/partner" element={<PartnerSignupPage />} />
          <Route path="/signup/complete" element={<SignupCompletePage />} />
          <Route path="/cafes" element={<HomePage />} />
          <Route path="/qr-auth" element={<QrAuthPage />} />
          <Route path="/favorites" element={<HomePage />} />
          <Route path="/customer-center" element={<HomePage />} />
          <Route path="*" element={<Navigate to="/" replace />} />
        </Routes>
      </BrowserRouter>
    </AuthProvider>
  )
}
