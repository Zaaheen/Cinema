import { useEffect, useState } from 'react'
import QRCode from 'qrcode'
import { ticketQrPayload } from '../lib/ticketQr'

export function TicketQr({ ticket }) {
  const payload = ticketQrPayload(ticket)
  const [image, setImage] = useState(null)
  const [errorPayload, setErrorPayload] = useState(null)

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
      {image?.payload === payload ? <img src={image.dataUrl} width="160" height="160" alt={`Mã QR vé ghế ${ticket.seatLabel}`} /> : errorPayload === payload ? <span className="text-center text-sm text-black">Không tạo được QR</span> : <span className="text-sm text-black" role="status">Đang tạo QR…</span>}
    </div> : null}
    <figcaption><strong className="block">Ghế {ticket.seatLabel}</strong><span className="mt-1 block break-all text-sm text-on-surface-variant">Mã vé {ticket.ticketCode}</span>{payload ? <span className="mt-2 block text-sm text-on-surface-variant">Xuất trình mã này tại rạp. Vé cần được kiểm tra trạng thái trước khi vào phòng chiếu.</span> : <span className="mt-2 block text-sm text-error">Vé không còn ở trạng thái có thể xuất trình.</span>}</figcaption>
  </figure>
}
