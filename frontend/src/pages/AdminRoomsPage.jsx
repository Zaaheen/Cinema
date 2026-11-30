import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { createAdminRoom, createAdminSeat, getAdminRoom, updateAdminRoom, updateAdminSeat } from '../api/adminRooms'
import { getAdminRooms } from '../api/adminShowtimes'
import { getErrorMessage } from '../lib/errors'

const emptySeat = { rowLabel: '', seatNumber: '', seatType: 'STANDARD', status: 'AVAILABLE' }

export function AdminRoomsPage() {
  const [rooms, setRooms] = useState([])
  const [selectedId, setSelectedId] = useState('')
  const [detail, setDetail] = useState(null)
  const [roomName, setRoomName] = useState('')
  const [roomStatus, setRoomStatus] = useState('ACTIVE')
  const [newName, setNewName] = useState('')
  const [seat, setSeat] = useState(emptySeat)
  const [editingSeatId, setEditingSeatId] = useState(null)
  const [revision, setRevision] = useState(0)
  const [loading, setLoading] = useState(true)
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')

  useEffect(() => {
    const controller = new AbortController()
    getAdminRooms({ signal: controller.signal })
      .then((items) => { setRooms(items); setLoading(false) })
      .catch((cause) => { if (cause?.code !== 'ERR_CANCELED') { setError(getErrorMessage(cause)); setLoading(false) } })
    return () => controller.abort()
  }, [revision])

  useEffect(() => {
    if (!selectedId) return undefined
    const controller = new AbortController()
    getAdminRoom(selectedId, { signal: controller.signal })
      .then((item) => {
        setDetail(item)
        setRoomName(item.name)
        setRoomStatus(item.status)
      })
      .catch((cause) => { if (cause?.code !== 'ERR_CANCELED') setError(getErrorMessage(cause)) })
    return () => controller.abort()
  }, [selectedId, revision])

  function chooseRoom(value) {
    setSelectedId(value)
    setDetail(null)
    setSeat(emptySeat)
    setEditingSeatId(null)
    setError('')
    setNotice('')
  }

  async function runSave(action, success) {
    setSaving(true)
    setError('')
    setNotice('')
    try {
      const result = await action()
      setNotice(success)
      setRevision((value) => value + 1)
      return result
    } catch (cause) {
      setError(getErrorMessage(cause))
      return null
    } finally {
      setSaving(false)
    }
  }

  async function submitNewRoom(event) {
    event.preventDefault()
    const created = await runSave(() => createAdminRoom({ name: newName.trim(), status: 'ACTIVE' }), 'Đã tạo phòng chiếu.')
    if (created) { setNewName(''); chooseRoom(String(created.id)); setNotice('Đã tạo phòng chiếu.') }
  }

  async function submitRoom(event) {
    event.preventDefault()
    await runSave(() => updateAdminRoom(detail.id, { name: roomName.trim(), status: roomStatus }), 'Đã cập nhật phòng chiếu.')
  }

  async function submitSeat(event) {
    event.preventDefault()
    const payload = { ...seat, rowLabel: seat.rowLabel.trim().toUpperCase(), seatNumber: Number(seat.seatNumber) }
    const result = await runSave(
      () => editingSeatId ? updateAdminSeat(detail.id, editingSeatId, payload) : createAdminSeat(detail.id, payload),
      editingSeatId ? 'Đã cập nhật ghế.' : 'Đã thêm ghế.',
    )
    if (result) { setSeat(emptySeat); setEditingSeatId(null) }
  }

  function beginSeatEdit(item) {
    setSeat({ rowLabel: item.rowLabel, seatNumber: String(item.seatNumber), seatType: item.seatType, status: item.status })
    setEditingSeatId(item.id)
    setError('')
    setNotice('')
  }

  return <section className="price-admin admin-rooms studio-rooms">
    <header className="studio-heading"><div><p className="eyebrow">ĐIỀU HÀNH RẠP</p><h2>Phòng chiếu</h2><p>Tạo phòng và cấu hình ghế trước khi xếp lịch chiếu.</p></div><Link className="studio-button studio-button--primary" to="/admin/schedule">Xếp lịch chiếu</Link></header>
    {error ? <p className="price-admin__error" role="alert">{error}</p> : null}
    {notice ? <p className="admin-rooms__notice" role="status">{notice}</p> : null}
    <div className="admin-rooms__columns">
      <section className="price-admin__surface studio-panel" aria-labelledby="rooms-list-title">
        <h3 id="rooms-list-title">Phòng chiếu</h3>
        <form className="admin-rooms__form" onSubmit={submitNewRoom}>
          <label htmlFor="new-room-name">Tên phòng mới
            <input id="new-room-name" maxLength="50" required value={newName} onChange={(event) => setNewName(event.target.value)} />
          </label>
          <button className="price-admin__primary" type="submit" disabled={saving || !newName.trim()}>Tạo phòng</button>
        </form>
        {loading ? <p role="status">Đang tải phòng chiếu…</p> : null}
        {!loading && rooms.length === 0 ? <p>Chưa có phòng chiếu.</p> : null}
        <div className="admin-rooms__list studio-room-grid" role="group" aria-label="Chọn phòng chiếu">
          {rooms.map((item) => <button key={item.id} type="button" className={String(item.id) === selectedId ? 'studio-room-card studio-room-card--selected' : 'studio-room-card'} onClick={() => chooseRoom(String(item.id))} aria-pressed={String(item.id) === selectedId}>
            <span className="studio-room-grid__icon" aria-hidden="true">▦</span><strong>{item.name}</strong><small className={item.status === 'ACTIVE' ? 'studio-room-grid__status studio-room-grid__status--active' : 'studio-room-grid__status'}>{item.status === 'ACTIVE' ? 'Đang hoạt động' : 'Tạm ngừng'}</small>
          </button>)}
        </div>
      </section>

      <div className="admin-rooms__detail">
        {!selectedId ? <section className="price-admin__surface studio-panel"><h3>Chọn một phòng</h3><p>Chọn phòng bên trái để xem và cấu hình ghế.</p></section> : null}
        {selectedId && !detail ? <section className="price-admin__surface studio-panel"><p role="status">Đang tải sơ đồ ghế…</p></section> : null}
        {detail ? <>
          <section className="price-admin__surface studio-panel" aria-labelledby="room-detail-title">
            <h3 id="room-detail-title">Thông tin phòng</h3>
            {detail.layoutLocked ? <p className="price-admin__notice">Phòng đã có suất chiếu. Tên, trạng thái và sơ đồ ghế được khóa để bảo vệ lịch chiếu, đơn và vé.</p> : null}
            <form className="admin-rooms__form admin-rooms__form--two" onSubmit={submitRoom}>
              <label htmlFor="room-name">Tên phòng<input id="room-name" maxLength="50" required value={roomName} onChange={(event) => setRoomName(event.target.value)} disabled={detail.layoutLocked || saving} /></label>
              <label htmlFor="room-status">Trạng thái<select id="room-status" value={roomStatus} onChange={(event) => setRoomStatus(event.target.value)} disabled={detail.layoutLocked || saving}><option value="ACTIVE">Đang hoạt động</option><option value="INACTIVE">Tạm ngừng</option></select></label>
              <button className="price-admin__primary" type="submit" disabled={detail.layoutLocked || saving || !roomName.trim()}>Lưu phòng</button>
            </form>
          </section>

          <section className="price-admin__surface studio-panel" aria-labelledby="seats-title">
            <div className="admin-rooms__section-heading"><div><h3 id="seats-title">Sơ đồ ghế</h3><p>{detail.seats.length} ghế · loại Thường hoặc VIP · ghế không bán có trạng thái “Không khả dụng”.</p></div></div>
            <form className="admin-rooms__form admin-rooms__seat-form" onSubmit={submitSeat}>
              <label htmlFor="seat-row">Hàng<input id="seat-row" maxLength="5" pattern="[A-Za-z]{1,5}" required value={seat.rowLabel} onChange={(event) => setSeat({ ...seat, rowLabel: event.target.value })} disabled={detail.layoutLocked || saving} /></label>
              <label htmlFor="seat-number">Số ghế<input id="seat-number" type="number" min="1" required value={seat.seatNumber} onChange={(event) => setSeat({ ...seat, seatNumber: event.target.value })} disabled={detail.layoutLocked || saving} /></label>
              <label htmlFor="seat-type">Loại<select id="seat-type" value={seat.seatType} onChange={(event) => setSeat({ ...seat, seatType: event.target.value })} disabled={detail.layoutLocked || saving}><option value="STANDARD">Thường</option><option value="VIP">VIP</option></select></label>
              <label htmlFor="seat-status">Trạng thái<select id="seat-status" value={seat.status} onChange={(event) => setSeat({ ...seat, status: event.target.value })} disabled={detail.layoutLocked || saving}><option value="AVAILABLE">Có thể bán</option><option value="UNAVAILABLE">Không khả dụng</option></select></label>
              <div className="admin-rooms__actions"><button className="price-admin__primary" type="submit" disabled={detail.layoutLocked || saving || !seat.rowLabel.trim() || !seat.seatNumber}>{editingSeatId ? 'Lưu ghế' : 'Thêm ghế'}</button>{editingSeatId ? <button type="button" onClick={() => { setSeat(emptySeat); setEditingSeatId(null) }} disabled={saving}>Bỏ chỉnh sửa</button> : null}</div>
            </form>
            {detail.seats.length === 0 ? <p className="price-admin__empty">Phòng chưa có ghế. Thêm ghế trước khi tạo suất chiếu để khách có thể đặt vé.</p> : <div className="admin-rooms__table-wrap" role="region" aria-label="Danh sách ghế" tabIndex="0"><table><thead><tr><th scope="col">Vị trí</th><th scope="col">Loại</th><th scope="col">Trạng thái</th><th scope="col">Thao tác</th></tr></thead><tbody>{detail.seats.map((item) => <tr key={item.id}><th scope="row">{item.rowLabel}{item.seatNumber}</th><td>{item.seatType === 'VIP' ? 'VIP' : 'Thường'}</td><td>{item.status === 'AVAILABLE' ? 'Có thể bán' : 'Không khả dụng'}</td><td>{detail.layoutLocked ? '—' : <button type="button" onClick={() => beginSeatEdit(item)} disabled={saving}>Sửa ghế</button>}</td></tr>)}</tbody></table></div>}
          </section>
        </> : null}
      </div>
    </div>
  </section>
}
