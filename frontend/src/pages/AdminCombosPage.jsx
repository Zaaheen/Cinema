import { useEffect, useState } from 'react'
import { fetchAdminCombos, saveCombo } from '../api/comboAdmin'
import { getErrorMessage } from '../lib/errors'

const empty = { name: '', description: '', price: '', imageUrl: '', active: true }
const money = new Intl.NumberFormat('vi-VN', { style: 'currency', currency: 'VND', maximumFractionDigits: 0 })

export function AdminCombosPage() {
  const [items, setItems] = useState([])
  const [form, setForm] = useState(empty)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')
  const [loading, setLoading] = useState(true)
  const [saving, setSaving] = useState(false)

  useEffect(() => {
    fetchAdminCombos()
      .then(setItems)
      .catch((failure) => setError(getErrorMessage(failure)))
      .finally(() => setLoading(false))
  }, [])

  const submit = async (event) => {
    event.preventDefault()
    setError('')
    setNotice('')
    setSaving(true)
    try {
      const saved = await saveCombo({ ...form, price: Number(form.price) })
      setItems((old) => [...old.filter((item) => item.id !== saved.id), saved].sort((a, b) => a.id - b.id))
      setNotice(form.id ? 'Đã cập nhật combo.' : 'Đã tạo combo mới.')
      setForm(empty)
    } catch (failure) {
      setError(getErrorMessage(failure))
    } finally {
      setSaving(false)
    }
  }

  const edit = (item) => {
    setForm(item)
    setError('')
    setNotice('')
    document.getElementById('combo-form')?.scrollIntoView({ behavior: 'smooth', block: 'start' })
  }

  return <main className="admin-promotion combo-admin studio-dashboard">
    <header className="studio-heading"><div><p className="eyebrow">CINEMA STUDIO</p><h2>Combo và nước</h2><p>Giá niêm yết nguyên đồng. Đơn đã tạo giữ nguyên tên và giá lúc đặt.</p></div></header>
    {error ? <p role="alert" className="admin-promotion__submit-error">{error}</p> : null}
    {notice ? <p role="status" className="combo-admin__notice">{notice}</p> : null}
    <section className="studio-panel admin-promotion__form" id="combo-form" aria-labelledby="combo-form-title">
      <div className="admin-promotion__form-intro"><span className="admin-promotion__step">01</span><div><h3 id="combo-form-title">{form.id ? 'Sửa combo' : 'Thêm combo mới'}</h3><p>Thông tin này hiển thị cho khách khi chọn món trong checkout.</p></div></div>
      <form onSubmit={submit}>
        <div className="admin-promotion__grid">
          <label className="admin-promotion__field">Tên combo hoặc nước<input required maxLength="255" value={form.name} onChange={(e) => setForm({ ...form, name: e.target.value })} placeholder="Ví dụ: Bắp + Coca" /></label>
          <label className="admin-promotion__field">Giá niêm yết (VND)<input required type="number" min="1" step="1" inputMode="numeric" value={form.price} onChange={(e) => setForm({ ...form, price: e.target.value })} placeholder="20000" /></label>
          <label className="admin-promotion__field">Mô tả<textarea maxLength="2000" rows="3" value={form.description ?? ''} onChange={(e) => setForm({ ...form, description: e.target.value })} placeholder="Thành phần của combo" /></label>
          <label className="admin-promotion__field">URL ảnh <span className="admin-promotion__hint">(không bắt buộc)</span><input type="url" maxLength="500" value={form.imageUrl ?? ''} onChange={(e) => setForm({ ...form, imageUrl: e.target.value })} placeholder="https://…" /></label>
        </div>
        <label className="combo-admin__toggle"><input type="checkbox" checked={form.active} onChange={(e) => setForm({ ...form, active: e.target.checked })} /><span>Đang bán</span></label>
        <div className="admin-promotion__actions"><button type="submit" disabled={saving} className="studio-button studio-button--primary">{saving ? 'Đang lưu…' : form.id ? 'Lưu thay đổi' : 'Tạo combo'}</button>{form.id ? <button type="button" className="studio-button" onClick={() => setForm(empty)}>Hủy sửa</button> : null}</div>
      </form>
    </section>
    <section aria-labelledby="combo-catalog-title">
      <div className="admin-promotion__section-heading"><div><h3 id="combo-catalog-title">Danh mục đang quản lý</h3><p>{items.length} món trong danh mục</p></div></div>
      {loading ? <p role="status" className="studio-panel">Đang tải danh mục…</p> : items.length === 0 ? <div className="studio-panel"><h4>Chưa có combo hoặc nước</h4><p>Thêm món đầu tiên ở biểu mẫu phía trên.</p></div> : <ul className="admin-promotion__items combo-admin__items">{items.map((item) => <li key={item.id} className="admin-promotion__item studio-panel">
        <div className="admin-promotion__item-top"><span className="admin-promotion__code">COMBO #{item.id}</span><span className={'admin-promotion__status admin-promotion__status--' + (item.active ? 'effective' : 'inactive')}>{item.active ? 'Đang bán' : 'Ngừng bán'}</span></div>
        <h4>{item.name}</h4><p className="admin-promotion__item-description">{item.description || 'Chưa có mô tả'}</p>
        <div className="admin-promotion__item-facts"><div><span>Giá niêm yết</span><strong>{money.format(item.price)}</strong></div></div>
        <div className="admin-promotion__item-actions"><button type="button" className="studio-button" onClick={() => edit(item)}>Sửa combo</button></div>
      </li>)}</ul>}
    </section>
  </main>
}
