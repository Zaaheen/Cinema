import { useEffect, useState } from 'react'
import { adminCancelBooking, confirmRefund, fetchPendingRefunds } from '../api/booking'
import { getErrorMessage } from '../lib/errors'

const money = new Intl.NumberFormat('vi-VN', { style: 'currency', currency: 'VND', maximumFractionDigits: 0 })
const date = new Intl.DateTimeFormat('vi-VN', { dateStyle: 'medium', timeStyle: 'short', timeZone: 'Asia/Ho_Chi_Minh' })

export function AdminRefundsPage() {
  const [items, setItems] = useState([])
  const [references, setReferences] = useState({})
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')
  const [loading, setLoading] = useState(true)
  const [saving, setSaving] = useState(null)
  const [bookingId, setBookingId] = useState('')
  const [reason, setReason] = useState('')

  useEffect(() => {
    fetchPendingRefunds()
      .then(setItems)
      .catch((failure) => setError(getErrorMessage(failure)))
      .finally(() => setLoading(false))
  }, [])

  const confirm = async (item) => {
    if (!references[item.bookingId]?.trim()) return
    setSaving(item.bookingId)
    setError('')
    setNotice('')
    try {
      await confirmRefund(item.bookingId, { amount: item.refundAmount, refundReference: references[item.bookingId].trim() })
      setItems((old) => old.filter((entry) => entry.bookingId !== item.bookingId))
      setNotice('Đã ghi nhận kết quả hoàn cho đơn #' + item.bookingId + '.')
    } catch (failure) {
      setError(getErrorMessage(failure))
    } finally {
      setSaving(null)
    }
  }

  const cancel = async (event) => {
    event.preventDefault()
    setSaving('cancel')
    setError('')
    setNotice('')
    try {
      const result = await adminCancelBooking(Number(bookingId), reason.trim())
      if (result.refundStatus === 'PENDING') setItems((old) => [result, ...old.filter((item) => item.bookingId !== result.bookingId)])
      setBookingId('')
      setReason('')
      setNotice('Đã hủy đơn #' + result.bookingId + '.')
    } catch (failure) {
      setError(getErrorMessage(failure))
    } finally {
      setSaving(null)
    }
  }

  return <main className="admin-promotion admin-refunds studio-dashboard">
    <header className="studio-heading"><div><p className="eyebrow">CINEMA STUDIO</p><h2>Hoàn tiền</h2><p>Chỉ xác nhận sau khi đã hoàn đủ tiền qua VNPAY thủ công và có mã tham chiếu.</p></div></header>
    <p className="price-admin__notice">Xác nhận hoàn trong Cinema sẽ ghi thời điểm hoàn và xử lý điểm thành viên. Thao tác này không gửi lệnh hoàn tiền tới VNPAY.</p>
    {error ? <p role="alert" className="admin-promotion__submit-error">{error}</p> : null}
    {notice ? <p role="status" className="admin-refunds__notice">{notice}</p> : null}

    <section className="studio-panel admin-promotion__form" aria-labelledby="admin-cancel-title">
      <div className="admin-promotion__form-intro"><span className="admin-promotion__step">01</span><div><h3 id="admin-cancel-title">Admin hủy thay trước mốc 2 giờ</h3><p>Ghi rõ lý do để đối soát với khách hàng.</p></div></div>
      <form onSubmit={cancel}>
        <div className="admin-promotion__grid">
          <label className="admin-promotion__field">ID đơn<input required type="number" min="1" value={bookingId} onChange={(event) => setBookingId(event.target.value)} /></label>
          <label className="admin-promotion__field">Lý do hủy<input required maxLength="500" value={reason} onChange={(event) => setReason(event.target.value)} /></label>
        </div>
        <div className="admin-promotion__actions"><button type="submit" className="studio-button price-admin__danger" disabled={saving === 'cancel'}>{saving === 'cancel' ? 'Đang hủy…' : 'Hủy đơn'}</button></div>
      </form>
    </section>

    <section aria-labelledby="pending-refunds-title">
      <div className="admin-promotion__section-heading"><div><h3 id="pending-refunds-title">Đang chờ hoàn tiền</h3><p>{items.length} đơn cần đối soát</p></div></div>
      {loading ? <p role="status" className="studio-panel">Đang tải danh sách…</p> : items.length === 0 ? <div className="studio-panel"><h4>Không có đơn chờ xác nhận hoàn</h4></div> : <div className="admin-promotion__items">{items.map((item) => <article key={item.bookingId} className="admin-promotion__item admin-refunds__item studio-panel">
        <div className="admin-promotion__item-top"><span className="admin-promotion__code">ĐƠN #{item.bookingId}</span><span className="admin-promotion__status admin-promotion__status--upcoming">Chờ hoàn</span></div>
        <h4>{money.format(item.refundAmount)}</h4>
        <p className="admin-promotion__item-description">Hủy lúc {date.format(new Date(item.cancelledAt))}{item.reason ? ' · ' + item.reason : ''}</p>
        <label className="admin-promotion__field">Mã tham chiếu hoàn tiền<input required maxLength="120" value={references[item.bookingId] ?? ''} onChange={(event) => setReferences((old) => ({ ...old, [item.bookingId]: event.target.value }))} /></label>
        <div className="admin-promotion__item-actions"><button type="button" className="studio-button studio-button--primary" disabled={saving === item.bookingId || !references[item.bookingId]?.trim()} onClick={() => confirm(item)}>Xác nhận đã hoàn</button></div>
      </article>)}</div>}
    </section>
  </main>
}
