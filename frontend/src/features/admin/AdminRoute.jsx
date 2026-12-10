import { Navigate, Outlet } from 'react-router'
import { getStoredAuthSession } from '../../shared/api/tokenStorage'
import { mockMode } from '../auth/services/authApi'

// 관리자 화면 접근 가드. App.jsx 에서 관리자 경로를 이 Route 안에 넣는다.
//   <Route element={<AdminRoute />}>
//     <Route path="/admin/reports" element={<ReportsPage />} />
//   </Route>
// 화면 이동만 막는다. 실제 권한 검사는 백엔드 /api/admin/** (ADMIN) 가 한다.
export default function AdminRoute() {
  // Mock 로그인은 세션을 저장하지 않으므로 개발 Mock 모드에서는 통과시킨다 (배포 빌드에서는 항상 false)
  if (mockMode) return <Outlet />

  // shortcut: 토큰 만료는 확인하지 않음, 만료 시 API 가 401 EXPIRED_TOKEN 을 주므로 공통 응답 처리가 생기면 거기서 로그아웃
  const isAdmin = getStoredAuthSession()?.user?.role === 'ADMIN'
  return isAdmin ? <Outlet /> : <Navigate to="/admin/login" replace />
}
