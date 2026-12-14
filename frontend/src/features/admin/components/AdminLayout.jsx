import { Outlet } from 'react-router'
import AdminSidebar from './AdminSidebar'
import AdminHeader from './AdminHeader'
import '../styles/adminLayout.css'

// 인증은 상위 Route에서 처리한다. 각 담당 페이지는 Outlet에 연결한다.
export default function AdminLayout() {
  return (
    <div className="bt-admin-shell">
      <a className="bt-admin-skip" href="#bt-admin-content">본문으로 이동</a>
      <AdminHeader />
      <div className="bt-admin-workspace">
        <AdminSidebar />
        <main id="bt-admin-content" className="bt-admin-content" tabIndex={-1}>
          <Outlet />
        </main>
      </div>
    </div>
  )
}
