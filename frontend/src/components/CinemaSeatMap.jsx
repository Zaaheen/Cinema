
const STATUS = {
    AVAILABLE: { label: 'Còn trống', className: 'seat--available' },
    OWN_HELD: { label: 'Bạn đang giữ', className: 'seat--own-held' },
    HELD: { label: 'Đang giữ', className: 'seat--held' },
    SOLD: { label: 'Đã bán', className: 'seat--sold' },
    UNAVAILABLE: { label: 'Không sử dụng', className: 'seat--unavailable' },
    NOT_FOR_SALE: { label: 'Không bán vé', className: 'seat--not-for-sale' },
}

export default function CinemaSeatMap({
                                          seats = [],
                                          selectedSeatIds = [],
                                          onToggleSeat,
                                          disabled = false,
                                      }) {
    const rows = Object.entries(
        seats.reduce((result, seat) => {
            const row = seat.rowLabel || '?'
            if (!result[row]) result[row] = []
            result[row].push(seat)
            return result
        }, {})
    ).sort(([a], [b]) => a.localeCompare(b))

    return (
        <section className="leader-seat-map" role="group" aria-label="Sơ đồ chọn ghế">
            <div className="leader-seat-map__screen-wrap">
                <div className="leader-seat-map__screen">
                    MÀN HÌNH CHIẾU / SCREEN
                </div>
                <p>Vui lòng chọn ghế còn trống</p>
            </div>

            <div className="leader-seat-map__rows">
                {rows.map(([rowLabel, rowSeats]) => {
                    const orderedSeats = [...rowSeats].sort(
                        (a, b) => a.seatNumber - b.seatNumber
                    )

                    return (
                        <div
                            className="leader-seat-map__row"
                            key={rowLabel}
                            role="group"
                            aria-label={`Hàng ${rowLabel}`}
                        >
                            <span className="leader-seat-map__row-label">
                                {rowLabel}
                            </span>

                            <div className="leader-seat-map__seat-list">
                                {orderedSeats.map((seat) => {
                                    const selected = selectedSeatIds.includes(seat.id)
                                    const status = selected
                                        ? { label: 'Bạn đang chọn', className: 'seat--selected' }
                                        : STATUS[seat.availability] || STATUS.UNAVAILABLE

                                    const canSelect =
                                        seat.availability === 'AVAILABLE' &&
                                        !disabled

                                    const content = seat.seatNumber

                                    return canSelect ? (
                                        <button
                                            key={seat.id}
                                            type="button"
                                            className={`leader-seat ${status.className}`}
                                            aria-label={`Ghế ${rowLabel}${seat.seatNumber}, ${status.label}`}
                                            aria-pressed={selected}
                                            title={`${rowLabel}${seat.seatNumber} - ${status.label}`}
                                            onClick={() => onToggleSeat?.(seat)}
                                        >
                                            {content}
                                        </button>
                                    ) : (
                                        <span
                                            key={seat.id}
                                            className={`leader-seat ${status.className}`}
                                            role="img"
                                            title={`${rowLabel}${seat.seatNumber} - ${status.label}`}
                                            aria-label={`Ghế ${rowLabel}${seat.seatNumber}, ${status.label}`}
                                        >
                                            {content}
                                        </span>
                                    )
                                })}
                            </div>

                            <span className="leader-seat-map__row-label">
                                {rowLabel}
                            </span>
                        </div>
                    )
                })}
            </div>

            <div className="leader-seat-map__legend">
                {Object.entries(STATUS).map(([key, value]) => (
                    <div className="leader-seat-map__legend-item" key={key}>
                        <span className={`leader-seat leader-seat--sample ${value.className}`} />
                        <span>{value.label}</span>
                    </div>
                ))}
            </div>
        </section>
    )
}
