import { useEffect, useRef, useState } from 'react'
import { Html5Qrcode } from 'html5-qrcode'
import { PrintableTickets } from '../../components/PrintableTickets'
import { confirmCheckIn, lookupCheckIn } from '../../api/staffCheckIn'
import '../../styles/christmas-staff.css'
import '../../styles/staff-checkin.css'

const BOOKING_CODE = /^CB[0-9a-f]{18}$/i

const statusLabels = {
  PAID: 'Đã thanh toán',
  PENDING_PAYMENT: 'Chờ thanh toán',
  CANCELLED: 'Đã hủy',
  EXPIRED: 'Hết hạn giữ ghế',
  REFUND_PENDING: 'Chờ hoàn tiền',
  REFUNDED: 'Đã hoàn tiền',
  RECONCILIATION_REQUIRED: 'Cần đối soát',
}

const errorMessages = {
  INVALID_BOOKING_CODE: 'Mã đơn không hợp lệ. Mã đơn có dạng CB + 18 ký tự.',
  BOOKING_NOT_FOUND: 'Không tìm thấy đơn đặt vé với mã này.',
  BOOKING_NOT_PAID: 'Đơn chưa thanh toán nên chưa thể check-in hoặc in vé.',
  CHECK_IN_NOT_OPEN: 'Chưa đến cửa sổ thời gian check-in của suất chiếu này.',
  NO_PRINTABLE_TICKETS: 'Đơn không còn vé hợp lệ để in. Kiểm tra trạng thái vé hoặc liên hệ quản trị.',
  EMPLOYEE_NOT_FOUND: 'Tài khoản chưa có hồ sơ nhân viên.',
  EMPLOYEE_ACCOUNT_NOT_ACTIVE: 'Tài khoản nhân viên không còn hoạt động.',
  EMPLOYEE_ROLE_REQUIRED: 'Tài khoản không có quyền check-in tại quầy.',
}

const dateTime = new Intl.DateTimeFormat('vi-VN', {
  timeZone: 'Asia/Ho_Chi_Minh',
  dateStyle: 'medium',
  timeStyle: 'short',
})

const money = new Intl.NumberFormat('vi-VN', {
  style: 'currency',
  currency: 'VND',
  maximumFractionDigits: 0,
})

function errorMessage(error) {
  const code = error?.response?.data?.message
  return errorMessages[code]
    || (typeof code === 'string' && code.trim() ? code : '')
    || error?.message
    || 'Không thể xử lý yêu cầu check-in.'
}

function printableTickets(result) {
  return (result?.tickets || []).filter((ticket) => ticket.status === 'ISSUED')
}

export default function StaffCheckInPage() {
  const [bookingCode, setBookingCode] = useState('')
  const [result, setResult] = useState(null)
  const [confirmed, setConfirmed] = useState(null)
  const [error, setError] = useState('')
  const [loading, setLoading] = useState(false)
  const [confirming, setConfirming] = useState(false)
  const [scanning, setScanning] = useState(false)
  const [scanError, setScanError] = useState('')
  const [decoding, setDecoding] = useState(false)
  const scannerRef = useRef(null)
  const decodingRef = useRef(false)

  useEffect(() => () => {
    const scanner = scannerRef.current
    if (scanner) {
      scanner.stop().catch(() => {})
      scanner.clear?.()
    }
  }, [])

  const stopScanner = async () => {
    const scanner = scannerRef.current
    scannerRef.current = null
    setScanning(false)
    if (!scanner) return
    try { await scanner.stop() } catch { /* camera đã dừng */ }
    try { scanner.clear() } catch { /* element đã bị gỡ */ }
  }

  const loadBooking = async (value) => {
    const code = String(value || '').trim()
    if (!BOOKING_CODE.test(code)) {
      setError(errorMessages.INVALID_BOOKING_CODE)
      setResult(null)
      setConfirmed(null)
      return
    }

    setLoading(true)
    setError('')
    setConfirmed(null)
    try {
      setResult(await lookupCheckIn(code))
    } catch (failure) {
      setResult(null)
      setError(errorMessage(failure))
    } finally {
      setLoading(false)
    }
  }

  const handleLookup = async (event) => {
    event.preventDefault()
    await loadBooking(bookingCode)
  }

  // Giải mã QR từ ảnh chụp màn hình/ảnh khách gửi hoặc ảnh chụp bằng điện thoại.
  const decodeImage = async (file) => {
    const decoder = new Html5Qrcode('checkin-file-reader', false)
    try {
      return await decoder.scanFile(file, false)
    } finally {
      try { decoder.clear() } catch { /* chưa render ảnh */ }
    }
  }

  const decodeAndLoad = async (file) => {
    if (decodingRef.current) return
    if (!file || !String(file.type || '').startsWith('image/')) {
      setScanError('Tệp đã chọn không phải ảnh. Hãy chọn ảnh chụp mã QR.')
      return
    }

    decodingRef.current = true
    setDecoding(true)
    setScanError('')
    setError('')
    try {
      const decoded = await decodeImage(file)
      const code = String(decoded || '').trim()
      setBookingCode(code)
      await loadBooking(code)
    } catch {
      setScanError('Không đọc được mã QR trong ảnh. Hãy chọn ảnh rõ hơn, dùng máy quét USB hoặc nhập mã thủ công.')
    } finally {
      decodingRef.current = false
      setDecoding(false)
    }
  }

  const handleImageFile = (event) => {
    const file = event.target.files?.[0]
    event.target.value = ''
    if (file) decodeAndLoad(file)
  }

  // Dán ảnh QR trực tiếp bằng Ctrl+V.
  const handlePaste = (event) => {
    const image = Array.from(event.clipboardData?.items || [])
      .find((entry) => String(entry.type || '').startsWith('image/'))
    const file = image?.getAsFile()
    if (!file) return
    event.preventDefault()
    decodeAndLoad(file)
  }

  const startScanner = async () => {
    setScanError('')
    setError('')
    if (!window.isSecureContext) {
      setScanError('Camera chỉ hoạt động trên HTTPS hoặc localhost. Hãy tải ảnh QR, dùng máy quét USB hoặc nhập mã thủ công.')
      return
    }

    setScanning(true)
    const scanner = new Html5Qrcode('checkin-qr-reader')
    scannerRef.current = scanner
    let handled = false

    try {
      // Không ép facingMode: máy tính thường chỉ có webcam trước nên constraint này bị từ chối.
      const cameras = await Html5Qrcode.getCameras()
      if (!cameras.length) throw new Error('NO_CAMERA')
      const preferred = cameras.find((camera) => /back|rear|environment|sau/i.test(camera.label || ''))
        || cameras[0]

      await scanner.start(
        preferred.id,
        { fps: 10, qrbox: { width: 240, height: 240 } },
        async (decodedText) => {
          if (handled) return
          handled = true
          const code = String(decodedText || '').trim()
          await stopScanner()
          setBookingCode(code)
          await loadBooking(code)
        },
        () => { /* bỏ qua frame chưa nhận dạng được */ },
      )
    } catch {
      scannerRef.current = null
      setScanning(false)
      setScanError('Không mở được camera (máy không có camera hoặc quyền bị từ chối). Hãy tải ảnh QR, dùng máy quét USB hoặc nhập mã thủ công.')
      try { scanner.clear() } catch { /* chưa khởi tạo */ }
    }
  }

  const handleConfirm = async () => {
    if (!result) return

    setConfirming(true)
    setError('')
    try {
      setConfirmed(await confirmCheckIn(result.bookingCode))
    } catch (failure) {
      setError(errorMessage(failure))
    } finally {
      setConfirming(false)
    }
  }

  const reset = async () => {
    await stopScanner()
    setBookingCode('')
    setResult(null)
    setConfirmed(null)
    setError('')
    setScanError('')
  }

  const activeBooking = confirmed || result
  const tickets = printableTickets(confirmed || result)
  const isPaid = activeBooking?.bookingStatus === 'PAID'
  const canConfirm = Boolean(result && isPaid && result.checkInOpen && printableTickets(result).length > 0)

  return (
    <main className="staff-christmas staff-checkin" onPaste={handlePaste}>
      <div className="staff-checkin__container">
        <p className="staff-christmas__eyebrow">QUẦY VÉ · CHECK-IN</p>
        <h1 className="staff-checkin__heading">Check-in &amp; in vé</h1>
        <p className="staff-checkin__description">
          Nhập mã đơn, quét bằng camera, tải ảnh QR hoặc dùng máy quét USB để xác minh đơn,
          sau đó in vé giấy. Mỗi vé in ra có một mã QR riêng để vào phòng chiếu.
        </p>

        <section className="checkin-card staff-checkin__scanner" aria-labelledby="checkin-lookup-heading">
          <h2 id="checkin-lookup-heading">Tìm đơn đặt vé</h2>

          <form className="checkin-form" onSubmit={handleLookup}>
            <label htmlFor="checkin-booking-code">Mã đơn</label>
            <div className="checkin-form__row">
              <input
                id="checkin-booking-code"
                type="text"
                inputMode="text"
                autoComplete="off"
                spellCheck="false"
                autoFocus
                placeholder="Ví dụ CB12ab34cd56ef789012"
                value={bookingCode}
                onChange={(event) => setBookingCode(event.target.value)}
              />
              <button type="submit" className="staff-christmas__button" disabled={loading || !bookingCode.trim()}>
                {loading ? 'Đang tìm…' : 'Tra cứu'}
              </button>
            </div>
          </form>

          <div className="checkin-scan">
            <button
              type="button"
              className="staff-christmas__button staff-christmas__button--vnpay"
              onClick={scanning ? stopScanner : startScanner}
            >
              {scanning ? 'Dừng quét camera' : 'Quét QR bằng camera'}
            </button>
            <label className="staff-christmas__button staff-christmas__button--vnpay checkin-file-button">
              {decoding ? 'Đang đọc ảnh…' : 'Tải ảnh QR'}
              <input
                type="file"
                accept="image/*"
                className="checkin-file-input"
                disabled={decoding}
                onChange={handleImageFile}
              />
            </label>
          </div>

          <p className="checkin-hint">
            Đầu đọc QR/barcode USB: bấm vào ô mã đơn rồi quét — mã tự điền và tra cứu ngay.
            Có thể dán ảnh QR bằng Ctrl+V khi khách gửi ảnh qua Zalo.
          </p>

          <div id="checkin-qr-reader" className={scanning ? 'checkin-scanner' : 'checkin-scanner checkin-scanner--hidden'} />
          <div id="checkin-file-reader" className="checkin-file-reader" aria-hidden="true" />
          {scanError ? <p className="checkin-message checkin-message--error" role="alert">{scanError}</p> : null}
        </section>

        {error ? (
          <div className="checkin-message checkin-message--error" role="alert">
            <strong>Không thể check-in</strong>
            <p>{error}</p>
          </div>
        ) : null}

        {activeBooking ? (
          <section className="checkin-card checkin-result" aria-labelledby="checkin-result-heading">
            <div className="checkin-result__head">
              <div>
                <p className="checkin-result__eyebrow">ĐƠN {activeBooking.bookingCode}</p>
                <h2 id="checkin-result-heading">{activeBooking.movieTitle}</h2>
              </div>
              <span className={`checkin-badge checkin-badge--${activeBooking.bookingStatus.toLowerCase()}`}>
                {statusLabels[activeBooking.bookingStatus] || activeBooking.bookingStatus}
              </span>
            </div>

            <dl className="checkin-details">
              <div><dt>Suất chiếu</dt><dd>{dateTime.format(new Date(activeBooking.startsAt))}</dd></div>
              <div><dt>Phòng</dt><dd>{activeBooking.roomName}</dd></div>
              <div><dt>Số vé</dt><dd>{activeBooking.ticketCount}</dd></div>
              <div><dt>Tổng tiền</dt><dd>{money.format(activeBooking.totalAmount ?? 0)}</dd></div>
              {activeBooking.memberName ? <div><dt>Khách hàng</dt><dd>{activeBooking.memberName}</dd></div> : null}
            </dl>

            {!activeBooking.checkInOpen ? (
              <p className="checkin-message checkin-message--warning" role="status">
                Ngoài cửa sổ check-in.
                {activeBooking.window?.opensAt ? ` Mở từ ${dateTime.format(new Date(activeBooking.window.opensAt))}.` : ''}
                {activeBooking.window?.closesAt ? ` Đóng lúc ${dateTime.format(new Date(activeBooking.window.closesAt))}.` : ''}
              </p>
            ) : null}

            {!isPaid ? (
              <p className="checkin-message checkin-message--warning" role="status">
                Đơn chưa ở trạng thái đã thanh toán nên chưa thể in vé.
              </p>
            ) : null}

            {confirmed ? (
              <>
                <p className="checkin-success" role="status">
                  Đã xác minh đơn. {tickets.length} vé sẵn sàng in.
                </p>
                <div className="checkin-actions">
                  <button type="button" className="staff-christmas__button" onClick={() => window.print()}>
                    In {tickets.length} vé
                  </button>
                  <button type="button" className="staff-christmas__button staff-christmas__button--vnpay" onClick={reset}>
                    Đơn tiếp theo
                  </button>
                </div>
              </>
            ) : (
              <div className="checkin-actions">
                <button
                  type="button"
                  className="staff-christmas__button"
                  disabled={!canConfirm || confirming}
                  onClick={handleConfirm}
                >
                  {confirming ? 'Đang xác nhận…' : 'Xác nhận check-in & chuẩn bị in'}
                </button>
                <button type="button" className="staff-christmas__button staff-christmas__button--vnpay" onClick={reset}>
                  Hủy
                </button>
              </div>
            )}
          </section>
        ) : null}

        {confirmed ? <PrintableTickets booking={confirmed} tickets={tickets} /> : null}
      </div>
    </main>
  )
}
