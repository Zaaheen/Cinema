import { useEffect } from 'react'
import { Navigate, Outlet, useLocation } from 'react-router-dom'
import { fetchMe } from '../api/auth'
import { useAuth } from '../auth/useAuth'

export function ProtectedRoute({ roles }) {
  const { isAuthenticated, isLoading, user } = useAuth()
  const location = useLocation()

  useEffect(() => {
    if (!isAuthenticated || isLoading) return
    void fetchMe().catch(() => {})
  }, [isAuthenticated, isLoading, location.pathname])

  if (isLoading) {
    return <p className="page-status">Đang kiểm tra phiên đăng nhập...</p>
  }

  if (!isAuthenticated) {
    return <Navigate to="/login" replace state={{ from: location.pathname }} />
  }

  if (roles && user && !roles.includes(user.role)) {
    return <Navigate to="/" replace />
  }

  return <Outlet />
}
