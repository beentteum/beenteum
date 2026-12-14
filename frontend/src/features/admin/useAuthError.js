import { useCallback } from 'react'
import { useNavigate } from 'react-router'
import { clearAuthSession } from '../../shared/api/tokenStorage'

// 401(만료·미로그인)이면 관리자 로그인으로 보내고 true
export default function useAuthError() {
  const navigate = useNavigate()
  return useCallback((error) => {
    if (error.response?.status !== 401) return false
    clearAuthSession()
    navigate('/admin/login', { replace: true })
    return true
  }, [navigate])
}
