import { useEffect, useRef } from 'react'
import { useLocation, useNavigate } from 'react-router'
import { clearAuthSession } from '../../../shared/api/tokenStorage'
import AdminIcon from './AdminIcon'

export default function AdminHeader() {
  const navigate = useNavigate()
  const location = useLocation()
  const profileRef = useRef(null)

  useEffect(() => {
    if (profileRef.current) profileRef.current.open = false
  }, [location.key])

  useEffect(() => {
    function handleOutsideClick(event) {
      const profile = profileRef.current
      if (profile?.open && !profile.contains(event.target)) profile.open = false
    }
    document.addEventListener('pointerdown', handleOutsideClick)
    return () => document.removeEventListener('pointerdown', handleOutsideClick)
  }, [])

  function handleLogout() {
    if (!window.confirm('로그아웃하시겠습니까? 저장하지 않은 변경사항은 사라질 수 있습니다.')) return
    clearAuthSession()
    navigate('/admin/login', { replace: true })
  }
  return (
    <header className="bt-admin-header">
      <div className="bt-admin-brand"><strong>BEENTEUM</strong><span>관리자 콘솔</span></div>
      <div className="bt-admin-header-actions">
        <button type="button" className="bt-admin-icon-button" disabled aria-label="검색 (연동 예정)" title="검색 연동 예정"><AdminIcon name="search" /></button>
        <button type="button" className="bt-admin-icon-button" disabled aria-label="알림 (연동 예정)" title="알림 연동 예정"><AdminIcon name="bell" /></button>
        <span className="bt-admin-header-divider" aria-hidden="true" />
        <details ref={profileRef} className="bt-admin-profile" onKeyDown={(event) => { if (event.key === 'Escape') { event.currentTarget.open = false; event.currentTarget.querySelector('summary')?.focus() } }}>
          <summary><span className="bt-admin-avatar"><AdminIcon name="user" /></span><span>시스템 관리자</span><AdminIcon name="chevron" /></summary>
          <div className="bt-admin-profile-panel"><button type="button" onClick={handleLogout}>로그아웃</button></div>
        </details>
      </div>
    </header>
  )
}
