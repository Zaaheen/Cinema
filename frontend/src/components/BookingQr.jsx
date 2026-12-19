import { useEffect, useState } from 'react'
import QRCode from 'qrcode'
import { bookingQrPayload } from '../lib/ticketQr'

/**
 * Một QR duy nhất cho cả đơn đặt vé online.
 *
 * <p>Khách xuất trình QR này tại quầy để nhân viên check-in và in vé giấy.
 * Từng vé vào rạp có QR riêng và chỉ được in tại quầy.</p>
 */
export function BookingQr({ booking, ticketCount }) {
  const payload = bookingQrPayload(booking)
  const [image, setImage] = useState(null)
  const [errorPayload, setErrorPayload] = useState(null)
  const count = Number(ticketCount ?? booking?.seats?.length ?? 0)

  useEffect(() => {
    if (!payload) return undefined
    let active = true
    QRCode.toDataURL(payload, {
      errorCorrectionLevel: 'M', margin: 3, width: 224,
      color: { dark: '#111111', light: '#ffffff' },
    }).then((dataUrl) => { if (active) setImage({ payload, dataUrl }) })
      .catch(() => { if (active) setErrorPayload(payload) })
    return () => { active = false }
  }, [payload])

  return <figure className="flex flex-col gap-3 rounded-xl border border-surface-container-high bg-surface-container-lowest p-4 sm:flex-row sm:items-center">
    {payload ? <div className="flex h-44 w-44 shrink-0 items-center justify-center overflow-hidden rounded-lg bg-white p-2">
      {image?.payload === payload ? <img src={image.dataUrl} width="160" height="160" alt={`Mã QR đơn ${booking.bookingCode}`} /> : errorPayload === payload ? <span className="text-center text-sm text-black">Không tạo được QR</span> : <span className="text-sm text-black" role="status">Đang tạo QR…</span>}
    </div> : null}
    <figcaption>
      <strong className="block">Mã đơn {booking?.bookingCode}</strong>
      <span className="mt-1 block text-sm text-on-surface-variant">{count > 0 ? `${count} vé trong đơn` : 'Đơn đặt vé'}</span>
      {payload ? <span className="mt-2 block text-sm text-on-surface-variant">Xuất trình mã này tại quầy để nhân viên check-in và in vé giấy. Mỗi vé vào rạp có một mã QR riêng khi in.</span> : <span className="mt-2 block text-sm text-error">Đơn chưa thanh toán hoặc không thể xuất trình mã nhận vé.</span>}
    </figcaption>
  </figure>
}
