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
import HomePage from './features/home/pages/HomePage'
import QrAuthPage from './features/fieldauth/pages/QrAuthPage'
import ReportsPage from './features/admin-report/ReportsPage'
import AnalysisPage from './features/admin-analysis/AnalysisPage'
import AuditLogPage from './features/admin-audit/AuditLogPage'
import DashboardPage from './features/admin-dashboard/DashboardPage'
import SpaceDataPage from './features/admin-space-data/SpaceDataPage'
import UsersPage from './features/admin-users/UsersPage'
import SettingsPage from './features/admin-settings/SettingsPage'

import AdminLayout from './features/admin/components/AdminLayout'
import AdminRoute from './features/admin/AdminRoute'
import AdminCafeListPage from './features/admin-cafe/pages/AdminCafeListPage'
import AdminCafeCreatePage from './features/admin-cafe/pages/AdminCafeCreatePage'
import AdminCafeDetailPage from './features/admin-cafe/pages/AdminCafeDetailPage'
import AdminCafeEditPage from './features/admin-cafe/pages/AdminCafeEditPage'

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

          {/* 공통 관리자 접근 가드 */}
          <Route path="/admin" element={<AdminRoute />}>
            <Route element={<AdminLayout />}>
              <Route index element={<Navigate to="spaces" replace />} />
              <Route path="dashboard" element={<DashboardPage />} />
              <Route path="space-data" element={<SpaceDataPage />} />
              <Route path="users" element={<UsersPage />} />
              <Route path="settings" element={<SettingsPage />} />
              <Route path="spaces" element={<AdminCafeListPage />} />
              <Route path="spaces/new" element={<AdminCafeCreatePage />} />
              <Route path="spaces/:cafeId" element={<AdminCafeDetailPage />} />
              <Route path="spaces/:cafeId/edit" element={<AdminCafeEditPage />} />
              <Route path="reports" element={<ReportsPage />} />
              <Route path="analysis" element={<AnalysisPage />} />
              <Route path="audit-logs" element={<AuditLogPage />} />
            </Route>
          </Route>

          <Route path="*" element={<Navigate to="/" replace />} />
        </Routes>
      </BrowserRouter>
    </AuthProvider>
  )
}
