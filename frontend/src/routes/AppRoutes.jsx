import { lazy, Suspense } from 'react'
import { Navigate, Outlet, Route, Routes } from 'react-router-dom'
import { MainLayout } from '../layouts/MainLayout'
import { AccountPage } from '../pages/AccountPage'
import { EmployeeDashboardPage } from '../pages/EmployeeDashboardPage'
import { StaffMoviePage } from '../pages/staff/StaffMoviePage'
import StaffSeatsPage from '../pages/staff/StaffSeatsPage'
import StaffSalesReportPage from '../pages/staff/StaffSalesReportPage'
import StaffCheckInPage from '../pages/staff/StaffCheckInPage'
import HomePage from '../pages/HomePage'
import LoginPage from '../pages/LoginPage'
import NotFoundPage from '../pages/NotFoundPage'
import { RegisterPage } from '../pages/RegisterPage'
import { MemberDashboardPage } from '../pages/MemberDashboardPage'
import { PromotionAdminPage } from '../pages/PromotionAdminPage'
import { PromotionFormPage } from '../pages/PromotionFormPage'
import { PromotionDetailPage } from '../pages/PromotionDetailPage'
import PromotionsPage from '../pages/PromotionsPage'
import { SeatPriceAdminPage } from '../pages/SeatPriceAdminPage'
import { AdminRoomsPage } from '../pages/AdminRoomsPage'
import SeatsPage from '../pages/SeatsPage'
import CheckoutPage from '../pages/CheckoutPage'
import PaymentResultPage from '../pages/PaymentResultPage'
import MyBookingsPage from '../pages/MyBookingsPage'
import MyPointsPage from '../pages/MyPointsPage'
import { AdminCombosPage } from '../pages/AdminCombosPage'
import { AdminRefundsPage } from '../pages/AdminRefundsPage'
import { AdminLayout } from '../components/AdminLayout'
import { AdminDashboardPage } from '../pages/AdminDashboardPage'
import { AdminShowtimeCalendarPage } from '../pages/AdminShowtimeCalendarPage'
import { AdminMovieListPage } from '../pages/AdminMovieListPage'
import { AdminMovieFormPage } from '../pages/AdminMovieFormPage'
import { AdminStaffPage } from '../pages/AdminStaffPage'
import { AdminShiftCalendarPage } from '../pages/AdminShiftCalendarPage'
import StaffShiftPage from '../pages/staff/StaffShiftPage'
import { ProtectedRoute } from './ProtectedRoute'
import { RoleHomeRoute } from './RoleHomeRoute'

// CSS giao diện Giáng sinh dành cho khu vực nhân viên
import '../styles/christmas-staff.css'

const MoviesPage = lazy(() => import('../pages/MoviesPage'))
const MovieDetailPage = lazy(() => import('../pages/MovieDetailPage'))

function CatalogRoute({ children }) {
    return (
        <Suspense fallback={<p className="page-status">Đang tải trang...</p>}>
            {children}
        </Suspense>
    )
}

// Lớp giao diện chung cho toàn bộ khu vực nhân viên
function EmployeeChristmasLayout() {
    return (
        <div className="employee-christmas">
            <div className="employee-christmas__content">
                <Outlet />
            </div>
        </div>
    )
}

export function AppRoutes() {
    return (
        <Routes>
            <Route path="/" element={<HomePage />} />
            <Route path="login" element={<LoginPage />} />
            <Route path="register" element={<RegisterPage />} />

            <Route
                path="movies"
                element={
                    <CatalogRoute>
                        <MoviesPage />
                    </CatalogRoute>
                }
            />

            <Route
                path="movies/:movieId"
                element={
                    <CatalogRoute>
                        <MovieDetailPage />
                    </CatalogRoute>
                }
            />

            <Route path="promotions" element={<PromotionsPage />} />
            <Route path="promotions/:promotionId" element={<PromotionDetailPage />} />
            <Route path="booking/seats" element={<SeatsPage />} />

            <Route element={<MainLayout />}>
                <Route element={<ProtectedRoute />}>
                    <Route path="dashboard" element={<RoleHomeRoute />} />
                </Route>

                <Route element={<ProtectedRoute roles={['MEMBER']} />}>
                    <Route path="account" element={<AccountPage />} />
                    <Route path="account/profile" element={<Navigate to="/account" replace />} />
                    <Route path="member" element={<MemberDashboardPage />} />
                    <Route path="checkout/:bookingId" element={<CheckoutPage />} />
                    <Route path="payment/result" element={<PaymentResultPage />} />
                    <Route path="member/bookings" element={<MyBookingsPage />} />
                    <Route path="member/points" element={<MyPointsPage />} />
                </Route>

                {/* Toàn bộ khu vực nhân viên dùng chung giao diện Giáng sinh */}
                <Route element={<ProtectedRoute roles={['EMPLOYEE']} />}>
                    <Route element={<EmployeeChristmasLayout />}>
                        <Route
                            path="employee"
                            element={<EmployeeDashboardPage />}
                        />

                        <Route
                            path="employee/ticket-sales"
                            element={<StaffMoviePage />}
                        />

                        <Route
                            path="employee/ticket-sales/seats"
                            element={<StaffSeatsPage />}
                        />

                        <Route
                            path="employee/check-in"
                            element={<StaffCheckInPage />}
                        />

                        <Route path="employee/shifts" element={<StaffShiftPage />} />

                        <Route
                            path="employee/sales-reports"
                            element={<StaffSalesReportPage />}
                        />
                    </Route>
                </Route>
            </Route>

            <Route element={<ProtectedRoute roles={['ADMIN']} />}>
                <Route path="admin" element={<AdminLayout />}>
                    <Route index element={<AdminDashboardPage />} />
                    <Route path="schedule" element={<AdminShowtimeCalendarPage />} />
                    <Route path="movies" element={<AdminMovieListPage />} />
                    <Route path="movies/new" element={<AdminMovieFormPage />} />
                    <Route path="movies/:movieId/edit" element={<AdminMovieFormPage />} />
                    <Route path="promotions" element={<PromotionAdminPage />} />
                    <Route path="promotions/new" element={<PromotionFormPage />} />
                    <Route path="promotions/:id" element={<PromotionDetailPage />} />
                    <Route path="promotions/:id/edit" element={<PromotionFormPage />} />
                    <Route path="seat-prices" element={<SeatPriceAdminPage />} />
                    <Route path="rooms" element={<AdminRoomsPage />} />
                    <Route path="staff" element={<AdminStaffPage />} />
                    <Route path="shifts" element={<AdminShiftCalendarPage />} />
                    <Route path="combos" element={<AdminCombosPage />} />
                    <Route path="refunds" element={<AdminRefundsPage />} />
                </Route>
            </Route>

            <Route path="*" element={<NotFoundPage />} />
        </Routes>
    )
}
