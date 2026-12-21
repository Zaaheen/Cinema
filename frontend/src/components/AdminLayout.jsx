import { useState } from 'react'
import { NavLink, Outlet, useLocation, useNavigate } from 'react-router-dom'
import { useAuth } from '../auth/useAuth'

const NAVIGATION = [
  { to: '/admin', label: 'Tổng quan', end: true },
  { to: '/admin/schedule', label: 'Lịch chiếu' },
  { to: '/admin/rooms', label: 'Phòng chiếu' },
  { to: '/admin/staff', label: 'Nhân viên' },
  { to: '/admin/shifts', label: 'Lịch phân ca' },
  { to: '/admin/movies', label: 'Phim' },
  { to: '/admin/promotions', label: 'Khuyến mãi' },
  { to: '/admin/seat-prices', label: 'Bảng giá vé' },
  { to: '/admin/combos', label: 'Combo và nước' },
  { to: '/admin/refunds', label: 'Hoàn tiền' },
]

const TITLES = {
  '/admin': 'Tổng quan vận hành',
  '/admin/schedule': 'Lịch chiếu',
  '/admin/movies': 'Quản lý phim',
  '/admin/promotions': 'Quản lý khuyến mãi',
  '/admin/seat-prices': 'Bảng giá vé',
  '/admin/rooms': 'Phòng chiếu',
  '/admin/staff': 'Quản lý nhân viên',
  '/admin/shifts': 'Lịch phân ca nhân viên',
  '/admin/combos': 'Quản lý combo và nước',
  '/admin/refunds': 'Xác nhận hoàn tiền',
}

export function AdminLayout() {
  const { logout, user } = useAuth()
  const navigate = useNavigate()
  const location = useLocation()
  const [navigationOpen, setNavigationOpen] = useState(false)
  const title = TITLES[location.pathname] || (location.pathname.includes('/movies/') ? 'Quản lý phim' : location.pathname.includes('/promotions/') ? 'Quản lý khuyến mãi' : 'Quản trị Cinema')

  async function handleLogout() {
    await logout()
    navigate('/login', { replace: true })
  }

  function closeNavigation() {
    setNavigationOpen(false)
  }

  return (
    <div className="admin-shell">
      <aside id="admin-navigation" className={`admin-sidebar${navigationOpen ? ' admin-sidebar--open' : ''}`} aria-label="Điều hướng quản trị">
        <div className="admin-sidebar__brand"><span className="admin-sidebar__mark" aria-hidden="true">▤</span><span>CINEMA<span>.</span><small>STUDIO ADMIN</small></span></div>
        <p className="admin-sidebar__caption">ĐIỀU HÀNH RẠP</p>
        <nav className="admin-sidebar__nav">
          {NAVIGATION.map((item) => (
            <NavLink key={item.to} to={item.to} end={item.end} onClick={closeNavigation} className={({ isActive }) => `admin-sidebar__link${isActive ? ' admin-sidebar__link--active' : ''}`}>
              {item.label}
            </NavLink>
          ))}
        </nav>
        <div className="admin-sidebar__profile"><span className="admin-sidebar__avatar" aria-hidden="true">QT</span><div><strong>{user?.fullName || user?.username}</strong><small>Quản trị viên</small></div></div>
      </aside>
      {navigationOpen ? <button className="admin-shell__scrim" type="button" aria-label="Đóng điều hướng" onClick={closeNavigation} /> : null}
      <div className="admin-content">
        <header className="admin-topbar">
          <button className="admin-topbar__menu" type="button" aria-expanded={navigationOpen} aria-controls="admin-navigation" onClick={() => setNavigationOpen((open) => !open)}>Menu</button>
          <div><p className="admin-topbar__crumb">Vận hành rạp <span>/</span> {title}</p><h1 className="visually-hidden">{title}</h1></div>
          <div className="admin-topbar__account"><span>{user?.fullName || user?.username}</span><button type="button" onClick={handleLogout}>Đăng xuất</button></div>
        </header>
        <main className="admin-main"><Outlet /></main>
      </div>
    </div>
  )
}
