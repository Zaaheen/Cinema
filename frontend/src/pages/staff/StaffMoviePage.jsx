
import { useEffect, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import {
    fetchShowtimesByDate,
    fetchMovies,
} from '../../api/catalog'

// Lấy ngày hiện tại theo múi giờ Việt Nam.
function getCinemaToday() {
    const parts = new Intl.DateTimeFormat('en-CA', {
        timeZone: 'Asia/Ho_Chi_Minh',
        year: 'numeric',
        month: '2-digit',
        day: '2-digit',
    }).formatToParts(new Date())

    const values = Object.fromEntries(
        parts.map((part) => [part.type, part.value])
    )

    return `${values.year}-${values.month}-${values.day}`
}

// Cộng thêm số ngày vào một ngày dạng YYYY-MM-DD.
function addDays(dateString, numberOfDays) {
    const [year, month, day] = dateString.split('-').map(Number)

    const date = new Date(Date.UTC(year, month - 1, day + numberOfDays))

    return date.toISOString().slice(0, 10)
}

// Hiển thị ngày theo định dạng tiếng Việt.
function formatDate(dateString) {
    const date = new Date(`${dateString}T00:00:00+07:00`)

    return new Intl.DateTimeFormat('vi-VN', {
        timeZone: 'Asia/Ho_Chi_Minh',
        weekday: 'short',
        day: '2-digit',
        month: '2-digit',
    }).format(date)
}

// Hiển thị giờ chiếu theo múi giờ Việt Nam.
function formatCinemaTime(dateTime) {
    return new Intl.DateTimeFormat('vi-VN', {
        timeZone: 'Asia/Ho_Chi_Minh',
        hour: '2-digit',
        minute: '2-digit',
        hour12: false,
    }).format(new Date(dateTime))
}

export function StaffMoviePage() {
    const navigate = useNavigate()

    const today = getCinemaToday()

    const [selectedDate, setSelectedDate] = useState(today)

    // Dữ liệu phim và suất chiếu được trả về theo ngày.
    const [dateMovies, setDateMovies] = useState([])
    const [comingSoonMovies, setComingSoonMovies] = useState([])
    const [loadingComingSoon, setLoadingComingSoon] = useState(false)
    const [comingSoonError, setComingSoonError] = useState('')

    const [loading, setLoading] = useState(false)
    const [error, setError] = useState('')

    const [selectedMovieId, setSelectedMovieId] = useState(null)
    const [selectedShowtimeId, setSelectedShowtimeId] = useState(null)
    // Tải danh sách phim sắp chiếu.
    useEffect(() => {
        let active = true

        async function loadComingSoonMovies() {
            try {
                setLoadingComingSoon(true)
                setComingSoonError('')

                const result = await fetchMovies({
                    status: 'COMING_SOON',
                    page: 0,
                    size: 20,
                })

                if (!active) return

                setComingSoonMovies(result?.content || [])
            } catch (error) {
                if (!active) return

                setComingSoonError(
                    error.response?.data?.message ||
                    error.message ||
                    'Không thể tải danh sách phim sắp chiếu.'
                )
            } finally {
                if (active) {
                    setLoadingComingSoon(false)
                }
            }
        }

        loadComingSoonMovies()

        return () => {
            active = false
        }
    }, [])

    // Tạo danh sách 7 ngày, bắt đầu từ hôm nay.
    const dates = Array.from({ length: 7 }, (_, index) => {
        return addDays(today, index)
    })

    // Lấy danh sách phim có suất chiếu khi nhân viên chọn ngày.
    useEffect(() => {
        let active = true

        async function loadShowtimesByDate() {
            try {
                setLoading(true)
                setError('')
                setDateMovies([])

                const result = await fetchShowtimesByDate(selectedDate)

                if (!active) return

                // Quầy chỉ bán phim đã khởi chiếu. Phim COMING_SOON
                // chỉ nằm ở khối "Phim sắp chiếu", không bán vé.
                setDateMovies(
                    (result || []).filter(
                        (item) => item.movie?.status === 'NOW_SHOWING'
                    )
                )
            } catch (error) {
                if (!active) return

                setError(
                    error.response?.data?.message ||
                    error.message ||
                    'Không thể tải lịch chiếu.'
                )
            } finally {
                if (active) {
                    setLoading(false)
                }
            }
        }

        loadShowtimesByDate()

        return () => {
            active = false
        }
    }, [selectedDate])

    // Tìm thông tin phim đang được chọn.
    const selectedMovieGroup = dateMovies.find(
        (item) => item.movie.id === selectedMovieId
    )

    // Lấy danh sách suất chiếu của phim đang chọn.
    const selectedShowtimes = selectedMovieGroup?.showtimes || []

    function handleSelectDate(date) {
        setSelectedDate(date)
        setSelectedMovieId(null)
        setSelectedShowtimeId(null)
    }

    function handleSelectMovie(movieId) {
        setSelectedMovieId(movieId)
        setSelectedShowtimeId(null)
    }

    function handleContinue() {
        if (!selectedShowtimeId) return

        navigate(
            `/employee/ticket-sales/seats?showtimeId=${selectedShowtimeId}`
        )
    }

    return (
        <main className="staff-christmas min-h-screen px-4 py-10 md:px-8">
            <div className="mx-auto max-w-6xl">

                {/* TIÊU ĐỀ */}
                <div>
                    <p className="staff-christmas__eyebrow mb-2">
                        Nhân viên
                    </p>

                    <h1 className="text-3xl font-semibold">
                        Bán vé tại quầy
                    </h1>

                    <p className="mt-2 text-on-surface-variant">
                        Chọn ngày, phim và suất chiếu để bán vé cho khách hàng.
                    </p>
                </div>

                {/* PHẦN 1: CHỌN NGÀY */}
                <section className="mt-10">
                    <h2 className="mb-5 text-xl font-semibold">
                        1. Chọn ngày chiếu
                    </h2>

                    <div className="grid grid-cols-2 gap-3 sm:grid-cols-4 md:grid-cols-7">
                        {dates.map((date, index) => (
                            <button
                                key={date}
                                type="button"
                                aria-pressed={selectedDate === date}
                                onClick={() => handleSelectDate(date)}
                                className={`min-h-20 rounded-xl border p-4 text-center transition-colors ${
                                    selectedDate === date
                                        ? 'border-primary bg-primary-container/30 ring-2 ring-primary'
                                        : 'border-outline-variant hover:border-primary'
                                }`}
                            >
                                <p className="text-sm text-on-surface-variant">
                                    {index === 0 ? 'Hôm nay' : formatDate(date)}
                                </p>

                                <p className="mt-2 text-lg font-bold">
                                    {date.slice(8, 10)}/{date.slice(5, 7)}
                                </p>

                                {selectedDate === date && (
                                    <p className="mt-2 text-xs font-bold text-primary">
                                        Đang chọn
                                    </p>
                                )}
                            </button>
                        ))}
                    </div>
                </section>

                {/* PHẦN 2: DANH SÁCH PHIM TRONG NGÀY */}
                <section className="mt-12">
                    <h2 className="mb-5 text-xl font-semibold">
                        2. Chọn phim
                    </h2>

                    <p className="mb-5 text-sm text-on-surface-variant">
                        Lịch chiếu ngày {formatDate(selectedDate)}
                    </p>

                    {loading && (
                        <p className="rounded-xl bg-surface-container p-5">
                            Đang tải danh sách phim và suất chiếu...
                        </p>
                    )}

                    {error && (
                        <p className="rounded-lg bg-error-container p-4 text-error">
                            {error}
                        </p>
                    )}

                    {!loading && !error && dateMovies.length === 0 && (
                        <p className="rounded-xl bg-surface-container p-5 text-on-surface-variant">
                            Không có phim đang chiếu nào có suất chiếu trong ngày này.
                        </p>
                    )}

                    {!loading && !error && dateMovies.length > 0 && (
                        <div className="grid grid-cols-2 gap-4 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-5">
                            {dateMovies.map((item) => {
                                const movie = item.movie
                                const isSelected = selectedMovieId === movie.id

                                return (
                                    <button
                                        key={movie.id}
                                        type="button"
                                        aria-pressed={isSelected}
                                        onClick={() => handleSelectMovie(movie.id)}
                                        className={`overflow-hidden rounded-xl border text-left transition-colors ${
                                            isSelected
                                                ? 'border-primary ring-2 ring-primary'
                                                : 'border-outline-variant hover:border-primary'
                                        }`}
                                    >
                                        {movie.posterUrl ? (
                                            <img
                                                src={movie.posterUrl}
                                                alt={movie.title}
                                                className="aspect-[2/3] w-full object-cover"
                                            />
                                        ) : (
                                            <div className="flex aspect-[2/3] items-center justify-center bg-surface-container text-sm text-outline">
                                                Chưa có poster
                                            </div>
                                        )}

                                        <div className="p-3">
                                            <h3 className="line-clamp-2 font-semibold">
                                                {movie.title}
                                            </h3>

                                            <p className="mt-1 text-sm text-on-surface-variant">
                                                {movie.durationMinutes} phút
                                            </p>

                                            <p className="mt-1 text-xs text-on-surface-variant">
                                                {movie.ageRating || 'Chưa phân loại'}
                                            </p>

                                            <p className="mt-2 text-sm font-semibold text-primary">
                                                {item.showtimes.length} suất chiếu
                                            </p>

                                            {isSelected && (
                                                <p className="mt-2 text-sm font-semibold text-primary">
                                                    Đã chọn
                                                </p>
                                            )}
                                        </div>
                                    </button>
                                )
                            })}
                        </div>
                    )}
                </section>

                {/* PHẦN 3: SUẤT CHIẾU CỦA PHIM ĐƯỢC CHỌN */}
                {selectedMovieGroup && (
                    <section className="mt-12">
                        <h2 className="mb-5 text-xl font-semibold">
                            3. Chọn suất chiếu
                        </h2>

                        <div className="mb-5 rounded-xl bg-surface-container p-4">
                            <p className="font-semibold">
                                Phim: {selectedMovieGroup.movie.title}
                            </p>

                            <p className="mt-1 text-sm text-on-surface-variant">
                                Ngày chiếu: {formatDate(selectedDate)}
                            </p>
                        </div>

                        {selectedShowtimes.length === 0 ? (
                            <p className="rounded-xl bg-surface-container p-5">
                                Phim này hiện không có suất chiếu.
                            </p>
                        ) : (
                            <div className="grid gap-3 sm:grid-cols-2 md:grid-cols-3 lg:grid-cols-4">
                                {selectedShowtimes.map((showtime) => (
                                    <button
                                        key={showtime.id}
                                        type="button"
                                        aria-pressed={selectedShowtimeId === showtime.id}
                                        onClick={() => setSelectedShowtimeId(showtime.id)}
                                        className={`min-h-24 rounded-xl border p-5 text-left transition-colors ${
                                            selectedShowtimeId === showtime.id
                                                ? 'border-primary bg-primary-container/20 ring-2 ring-primary'
                                                : 'border-outline-variant hover:border-primary'
                                        }`}
                                    >
                                        <p className="text-2xl font-bold text-primary">
                                            {formatCinemaTime(showtime.startsAt)}
                                        </p>

                                        <p className="mt-2 font-semibold">
                                            {showtime.roomName}
                                        </p>

                                        <p className="mt-1 text-sm text-on-surface-variant">
                                            {showtime.status}
                                        </p>

                                        {selectedShowtimeId === showtime.id && (
                                            <p className="mt-3 text-sm font-bold text-primary">
                                                Đã chọn suất này
                                            </p>
                                        )}
                                    </button>
                                ))}
                            </div>
                        )}
                    </section>
                )}

                {/* PHẦN 4: TIẾP TỤC */}
                {selectedShowtimeId && (
                    <div className="mt-10 flex justify-end">
                        <button
                            type="button"
                            onClick={handleContinue}
                            className="staff-christmas__button px-7 py-3"
                        >
                            Tiếp tục chọn ghế
                        </button>
                    </div>
                )}
                {/* PHIM SẮP CHIẾU */}
                <section className="mt-12">
                    <h2 className="mb-5 text-xl font-semibold">
                        Phim sắp chiếu
                    </h2>

                    {loadingComingSoon && (
                        <p className="rounded-xl bg-surface-container p-5">
                            Đang tải phim sắp chiếu...
                        </p>
                    )}

                    {comingSoonError && (
                        <p className="rounded-xl bg-error-container p-4 text-error">
                            {comingSoonError}
                        </p>
                    )}

                    {!loadingComingSoon &&
                        !comingSoonError &&
                        comingSoonMovies.length === 0 && (
                            <p className="rounded-xl bg-surface-container p-5 text-on-surface-variant">
                                Hiện chưa có phim sắp chiếu.
                            </p>
                        )}

                    {!loadingComingSoon && comingSoonMovies.length > 0 && (
                        <div className="grid grid-cols-2 gap-4 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-5">
                            {comingSoonMovies.map((movie) => (
                                <div
                                    key={movie.id}
                                    className="overflow-hidden rounded-xl border border-outline-variant"
                                >
                                    {movie.posterUrl ? (
                                        <img
                                            src={movie.posterUrl}
                                            alt={movie.title}
                                            className="aspect-[2/3] w-full object-cover"
                                        />
                                    ) : (
                                        <div className="flex aspect-[2/3] items-center justify-center bg-surface-container">
                                            Chưa có poster
                                        </div>
                                    )}

                                    <div className="p-3">
                                        <h3 className="line-clamp-2 font-semibold">
                                            {movie.title}
                                        </h3>

                                        <p className="mt-2 text-sm text-on-surface-variant">
                                            Khởi chiếu: {movie.releaseDate || 'Chưa cập nhật'}
                                        </p>

                                        <span className="mt-3 inline-block text-sm font-medium text-primary">
                            Sắp chiếu
                        </span>
                                    </div>
                                </div>
                            ))}
                        </div>
                    )}
                </section>

            </div>
        </main>
    )
}
