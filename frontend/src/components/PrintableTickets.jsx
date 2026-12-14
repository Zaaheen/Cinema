import { useEffect, useState } from 'react'
import { createPortal } from 'react-dom'
import QRCode from 'qrcode'
import '../styles/printable-tickets.css'

const dateTime = new Intl.DateTimeFormat('vi-VN', {
  timeZone: 'Asia/Ho_Chi_Minh',
  dateStyle: 'medium',
  timeStyle: 'short',
})

function PrintableQr({ code, seatLabel }) {
  const [image, setImage] = useState('')
  const [failed, setFailed] = useState(false)

  useEffect(() => {
    let active = true
    QRCode.toDataURL(code, { width: 220, margin: 2, errorCorrectionLevel: 'M' })
      .then((dataUrl) => { if (active) setImage(dataUrl) })
      .catch(() => { if (active) setFailed(true) })
    return () => { active = false }
  }, [code])

  return <div className="print-ticket__qr">
    {image
      ? <img src={image} alt={`Mã QR vé ghế ${seatLabel} (${code})`} />
      : <span role={failed ? 'alert' : 'status'}>{failed ? 'Không tạo được QR' : 'Đang tạo QR…'}</span>}
  </div>
}

/**
 * Bộ vé giấy để in cho khách.
 *
 * <p>Mỗi vé có QR riêng từ `ticketCode`; bố cục chung cho trang check-in và
 * trang bán vé tại quầy. Nội dung được render qua portal ra body để khi in
 * không bị cắt bởi layout hoặc khung cuộn của trang.</p>
 */
export function PrintableTickets({ booking, tickets, screenHidden = false }) {
  const list = (tickets || []).filter((ticket) => ticket.status === 'ISSUED' && ticket.ticketCode)

  if (!booking || !list.length) return null

  return createPortal(
    <section
      className={`print-ticket-area${screenHidden ? ' print-ticket-area--screen-hidden' : ''}`}
      aria-label="Vé để in"
    >
      {list.map((ticket) => (
        <article className="print-ticket" key={ticket.id}>
          <header className="print-ticket__header">
            <strong>CINEMA</strong>
            <span>Vé vào phòng chiếu</span>
          </header>

          <div className="print-ticket__body">
            <PrintableQr code={ticket.ticketCode} seatLabel={ticket.seatLabel} />

            <dl className="print-ticket__meta">
              <div><dt>Ghế</dt><dd>{ticket.seatLabel || '—'}</dd></div>
              <div><dt>Phòng</dt><dd>{booking.roomName || '—'}</dd></div>
              <div><dt>Phim</dt><dd>{booking.movieTitle || '—'}</dd></div>
              <div><dt>Suất chiếu</dt><dd>{booking.startsAt ? dateTime.format(new Date(booking.startsAt)) : '—'}</dd></div>
              <div><dt>Mã đơn</dt><dd>{booking.bookingCode}</dd></div>
              <div><dt>Mã vé</dt><dd className="print-ticket__code">{ticket.ticketCode}</dd></div>
            </dl>
          </div>
        </article>
      ))}
    </section>,
    document.body,
  )
}
