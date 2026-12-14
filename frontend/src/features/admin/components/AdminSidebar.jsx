import { NavLink } from 'react-router'
import AdminIcon from './AdminIcon'

// 경로 및 담당자 확정 후 해당 메뉴의 enabled를 true로 변경한다.
const menus = [
  { to: '/admin/dashboard', label: '대시보드', icon: 'dashboard', enabled: false },
  { to: '/admin/spaces', label: '공간 정보 관리', icon: 'space', enabled: false },
  { to: '/admin/space-data', label: '공간 상태 데이터 관리', icon: 'data', enabled: false },
  { to: '/admin/analysis', label: '공간 상태 분석 / 혼잡도 관리', icon: 'analysis', enabled: false },
  { to: '/admin/reports', label: '제보 관리', icon: 'report', enabled: false },
  { to: '/admin/audit-logs', label: '변경 이력', icon: 'history', enabled: false },
  { to: '/admin/users', label: '사용자 관리', icon: 'users', enabled: false },
  { to: '/admin/settings', label: '설정', icon: 'settings', enabled: false },
]

export default function AdminSidebar() {
  return (
    <aside className="bt-admin-sidebar">
      <nav aria-label="관리자 메뉴" className="bt-admin-nav">
        {menus.map(({ to, label, icon, enabled }) => {
          const content = <><AdminIcon name={icon} /><span>{icon === 'analysis' ? <>공간 상태 분석 /<br />혼잡도 관리</> : label}</span></>
          return enabled ? (
            <NavLink key={to} to={to} className={({ isActive }) => `bt-admin-menu${isActive ? ' bt-admin-menu--active' : ''}`}>
              {content}
            </NavLink>
          ) : (
            <span key={to} className="bt-admin-menu bt-admin-menu--disabled" aria-disabled="true" title="연동 예정">{content}</span>
          )
        })}
      </nav>
    </aside>
  )
}
