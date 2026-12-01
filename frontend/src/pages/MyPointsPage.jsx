import { useEffect, useMemo, useState } from 'react'
import { Link } from 'react-router-dom'
import { fetchMyPoints } from '../api/booking'
import { getErrorMessage } from '../lib/errors'

const time = new Intl.DateTimeFormat('vi-VN', { dateStyle: 'medium', timeStyle: 'short', timeZone: 'Asia/Ho_Chi_Minh' })
const localDay = (value) => {
  const parts = new Intl.DateTimeFormat('en-US', { timeZone: 'Asia/Ho_Chi_Minh', year: 'numeric', month: '2-digit', day: '2-digit' }).formatToParts(new Date(value))
  const part = (name) => parts.find((item) => item.type === name).value
  return `${part('year')}-${part('month')}-${part('day')}`
}

export default function MyPointsPage() {
  const [summary, setSummary] = useState(null)
  const [error, setError] = useState('')
  const [from, setFrom] = useState('')
  const [to, setTo] = useState('')
  const [type, setType] = useState('')

  useEffect(() => { fetchMyPoints().then(setSummary).catch((failure) => setError(getErrorMessage(failure))) }, [])
  const types = useMemo(() => [...new Set(summary?.history?.map((entry) => entry.type) ?? [])], [summary])
  const history = useMemo(() => (summary?.history ?? []).filter((entry) => {
    const day = localDay(entry.createdAt)
    return (!from || day >= from) && (!to || day <= to) && (!type || entry.type === type)
  }), [summary, from, to, type])

  return <section className="mx-auto max-w-4xl px-4 py-8 sm:px-6">
    <Link to="/account" className="text-primary underline">Về hồ sơ</Link>
    <h1 className="mt-5 text-3xl font-bold">Điểm thành viên</h1>
    {error ? <p role="alert" className="mt-4 text-error">{error}</p> : null}
    {summary ? <>
      <div className="mt-6 grid gap-4 sm:grid-cols-3"><div className="rounded-xl border border-surface-container-high bg-surface-container-low p-5"><p>Điểm khả dụng</p><strong className="text-3xl">{summary.availablePoints}</strong></div><div className="rounded-xl border border-surface-container-high bg-surface-container-low p-5"><p>Điểm tạm khóa chờ hoàn</p><strong className="text-3xl">{summary.pendingRefundPoints ?? 0}</strong></div><div className="rounded-xl border border-surface-container-high bg-surface-container-low p-5"><p>Điểm nợ cần đối soát</p><strong className="text-3xl">{summary.debtPoints}</strong></div></div>
      {summary.pendingRefundPoints > 0 ? <p className="mt-4 rounded-lg border border-surface-container-high bg-surface-container-low p-4 text-sm" role="status">Điểm từ đơn đã hủy đang tạm khóa. Cinema chỉ thu hồi điểm sau khi admin xác nhận đã hoàn tiền thực tế.</p> : null}
      <p className="mt-5 text-sm text-on-surface-variant">Cộng 1 điểm mỗi {summary.earnVndPerPoint.toLocaleString('vi-VN')}đ tiền vé thực trả. 1 điểm đổi {summary.redeemVndPerPoint.toLocaleString('vi-VN')}đ, tối đa {summary.maxRedeemPercent}% tiền vé. Khi còn nợ điểm, không thể dùng điểm.</p>
      <h2 className="mt-8 text-xl font-bold">Lịch sử điểm</h2>
      <div className="mt-4 grid gap-3 sm:grid-cols-3">
        <div><label htmlFor="points-from" className="mb-1 block text-sm">Từ ngày</label><input id="points-from" className="account-input" type="date" value={from} max={to || undefined} onChange={(event) => setFrom(event.target.value)} /></div>
        <div><label htmlFor="points-to" className="mb-1 block text-sm">Đến ngày</label><input id="points-to" className="account-input" type="date" value={to} min={from || undefined} onChange={(event) => setTo(event.target.value)} /></div>
        <div><label htmlFor="points-type" className="mb-1 block text-sm">Loại giao dịch</label><select id="points-type" className="account-input" value={type} onChange={(event) => setType(event.target.value)}><option value="">Tất cả</option>{types.map((item) => <option key={item} value={item}>{item}</option>)}</select></div>
      </div>
      {history.length ? <ul className="mt-4 space-y-2">{history.map((entry) => <li key={entry.id} className="rounded-lg border border-surface-container-high bg-surface-container-low p-4"><div className="flex flex-wrap justify-between gap-2"><span>{entry.description}</span><strong>{entry.points > 0 ? '+' : ''}{entry.points} điểm</strong></div><p className="mt-1 text-sm text-on-surface-variant">{time.format(new Date(entry.createdAt))}{entry.bookingId ? ` · Đơn #${entry.bookingId}` : ''}</p></li>)}</ul> : <p className="mt-4 text-on-surface-variant">Không có giao dịch trong khoảng đã chọn.</p>}
    </> : !error ? <p className="mt-5" role="status">Đang tải điểm…</p> : null}
  </section>
}
