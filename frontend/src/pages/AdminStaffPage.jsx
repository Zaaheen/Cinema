import { useCallback, useEffect, useState } from 'react'
import { createAdminStaff, deleteAdminStaff, getAdminStaff, getAdminStaffMember, updateAdminStaff } from '../api/adminStaff'
import { getErrorMessage } from '../lib/errors'

const emptyForm = { username: '', password: '', fullName: '', email: '', phone: '', status: 'ACTIVE' }

export function AdminStaffPage() {
  const [query, setQuery] = useState('')
  const [statusFilter, setStatusFilter] = useState('')
  const [page, setPage] = useState(0)
  const [revision, setRevision] = useState(0)
  const [data, setData] = useState(null)
  const [loadedRequestKey, setLoadedRequestKey] = useState('')
  const [error, setError] = useState('')
  const [listError, setListError] = useState('')
  const [notice, setNotice] = useState('')
  const [form, setForm] = useState(emptyForm)
  const [nameError, setNameError] = useState('')
  const [editingId, setEditingId] = useState(null)
  const [saving, setSaving] = useState(false)
  const requestKey = `${query.trim()}|${statusFilter}|${page}|${revision}`
  const loading = loadedRequestKey !== requestKey

  useEffect(() => {
    const controller = new AbortController()
    getAdminStaff({ q: query.trim(), status: statusFilter, page, signal: controller.signal })
      .then((result) => { setData(result); setListError(''); setLoadedRequestKey(requestKey) })
      .catch((cause) => { if (cause?.code !== 'ERR_CANCELED') { setListError(getErrorMessage(cause)); setLoadedRequestKey(requestKey) } })
    return () => controller.abort()
  }, [query, statusFilter, page, revision, requestKey])

  const resetForm = useCallback(() => { setForm(emptyForm); setEditingId(null); setNameError('') }, [])

  async function editStaff(id) {
    setError('')
    try {
      const staff = await getAdminStaffMember(id)
      setForm({ username: staff.username, password: '', fullName: staff.fullName, email: staff.email || '', phone: staff.phone || '', status: staff.status })
      setNameError('')
      setEditingId(id)
      setNotice('')
      document.getElementById('admin-staff-form')?.scrollIntoView({ behavior: 'smooth', block: 'start' })
    } catch (cause) { setError(getErrorMessage(cause)) }
  }

  function changeForm(event) {
    if (event.target.name === 'fullName' && event.target.value.trim()) setNameError('')
    setForm((current) => ({ ...current, [event.target.name]: event.target.value }))
  }

  async function submitForm(event) {
    event.preventDefault()
    setError('')
    if (!form.fullName.trim()) {
      setNameError('Vui lòng nhập họ và tên nhân viên.')
      document.getElementById('admin-staff-full-name')?.focus()
      return
    }
    setNameError('')
    setSaving(true)
    setNotice('')
    const payload = { fullName: form.fullName.trim(), email: form.email.trim(), phone: form.phone.trim(), status: form.status }
    try {
      if (editingId) await updateAdminStaff(editingId, payload)
      else await createAdminStaff({ username: form.username.trim(), password: form.password, ...payload })
      setNotice(editingId ? 'Đã cập nhật hồ sơ nhân viên.' : 'Đã tạo tài khoản nhân viên.')
      resetForm()
      setRevision((value) => value + 1)
    } catch (cause) {
      const fieldError = cause.response?.data?.errors?.find((item) => item.field === 'fullName')
      if (fieldError) setNameError(fieldError.message)
      else setError(getErrorMessage(cause))
    }
    finally { setSaving(false) }
  }

  async function removeStaff(staff) {
    if (!window.confirm(`Khóa tài khoản ${staff.username}? Nhân viên sẽ không thể đăng nhập; dữ liệu lịch sử vẫn được giữ.`)) return
    setError('')
    setNotice('')
    try {
      await updateAdminStaff(staff.id, { fullName: staff.fullName, email: staff.email || '', phone: staff.phone || '', status: 'LOCKED' })
      setNotice(`Đã khóa tài khoản ${staff.username}.`)
      if (editingId === staff.id) resetForm()
      setRevision((value) => value + 1)
    } catch (cause) { setError(getErrorMessage(cause)) }
  }

  async function deleteStaff() {
    if (!window.confirm(`Xóa vĩnh viễn tài khoản ${form.username}? Thao tác này không thể hoàn tác.`)) return
    const staffId = editingId
    const username = form.username
    setError('')
    setNotice('')
    setSaving(true)
    try {
      await deleteAdminStaff(staffId)
      let deleted = false
      try {
        await getAdminStaffMember(staffId)
      } catch (cause) {
        if (cause.response?.status === 404) deleted = true
        else throw cause
      }
      if (!deleted) {
        setError('Máy chủ vẫn còn tài khoản này. Hãy khởi động lại backend với phiên bản mới rồi thử lại.')
        setRevision((value) => value + 1)
        return
      }
      setData((current) => current ? {
        ...current,
        content: current.content.filter((staff) => staff.id !== staffId),
        totalElements: Math.max(0, current.totalElements - 1),
      } : current)
      setNotice(`Đã xóa tài khoản ${username}.`)
      resetForm()
      setRevision((value) => value + 1)
    } catch (cause) { setError(getErrorMessage(cause)) }
    finally { setSaving(false) }
  }

  async function restoreStaff(staff) {
    setError('')
    setNotice('')
    try {
      await updateAdminStaff(staff.id, { fullName: staff.fullName, email: staff.email || '', phone: staff.phone || '', status: 'ACTIVE' })
      setNotice(`Đã mở khóa tài khoản ${staff.username}.`)
      setRevision((value) => value + 1)
    } catch (cause) { setError(getErrorMessage(cause)) }
  }

  return <section className="admin-staff" aria-labelledby="admin-staff-title">
    <header className="admin-staff__header">
      <div><p className="eyebrow">TÀI KHOẢN VẬN HÀNH</p><h2 id="admin-staff-title">Quản lý nhân viên</h2><p>Tạo, cập nhật và khóa tài khoản nhân viên. Khóa tài khoản sẽ giữ lại dữ liệu lịch sử.</p></div>
    </header>

    {notice ? <p className="admin-staff__notice" role="status">{notice}</p> : null}
    {error ? <p className="admin-staff__error" role="alert">{error}</p> : null}

    <div className="admin-staff__columns">
      <section className="admin-staff__surface" aria-labelledby="admin-staff-list-title">
        <div className="admin-staff__section-heading"><div><h3 id="admin-staff-list-title">Danh sách nhân viên</h3><p>{listError ? 'Không tải được danh sách' : data ? `${data.totalElements} tài khoản` : 'Đang tải dữ liệu'}</p></div></div>
        <div className="admin-staff__filters">
          <label htmlFor="admin-staff-query">Tìm nhân viên<input id="admin-staff-query" type="search" value={query} placeholder="Tên, username, email hoặc số điện thoại" onChange={(event) => { setQuery(event.target.value); setPage(0) }} /></label>
          <label htmlFor="admin-staff-status">Trạng thái<select id="admin-staff-status" value={statusFilter} onChange={(event) => { setStatusFilter(event.target.value); setPage(0) }}><option value="">Tất cả</option><option value="ACTIVE">Đang hoạt động</option><option value="LOCKED">Đã khóa</option></select></label>
        </div>
        {loading ? <p className="admin-staff__empty" role="status">Đang tải nhân viên…</p> : null}
        {!loading && listError ? <div className="admin-staff__error" role="alert"><p>Không tải được danh sách nhân viên. {listError}</p><button type="button" onClick={() => setRevision((value) => value + 1)}>Thử lại</button></div> : null}
        {!loading && !listError && (data?.content?.length ?? 0) === 0 ? <p className="admin-staff__empty">Không tìm thấy nhân viên phù hợp.</p> : null}
        {!loading && !listError && data?.content?.length > 0 ? <div className="admin-staff__table-wrap" tabIndex="0" role="region" aria-label="Bảng nhân viên"><table>
          <thead><tr><th>Tài khoản</th><th>Liên hệ</th><th>Trạng thái</th><th>Thao tác</th></tr></thead>
          <tbody>{data.content.map((staff) => <tr key={staff.id}>
            <th scope="row"><strong>{staff.fullName}</strong><small>{staff.username}</small></th>
            <td>{staff.email || '—'}<small>{staff.phone || 'Chưa có số điện thoại'}</small></td>
            <td><span className={`admin-staff__badge admin-staff__badge--${staff.status.toLowerCase()}`}>{staff.status === 'ACTIVE' ? 'Hoạt động' : 'Đã khóa'}</span></td>
            <td><div className="admin-staff__row-actions"><button type="button" onClick={() => editStaff(staff.id)}>Sửa</button>{staff.status === 'ACTIVE' ? <button className="admin-staff__danger" type="button" onClick={() => removeStaff(staff)}>Khóa</button> : <button type="button" onClick={() => restoreStaff(staff)}>Mở khóa</button>}</div></td>
          </tr>)}</tbody>
        </table></div> : null}
        {data?.totalPages > 1 ? <nav className="admin-staff__pagination" aria-label="Phân trang nhân viên"><span>Trang {data.page + 1} / {data.totalPages}</span><div><button type="button" disabled={page <= 0} onClick={() => setPage((value) => value - 1)}>Trước</button><button type="button" disabled={page >= data.totalPages - 1} onClick={() => setPage((value) => value + 1)}>Sau</button></div></nav> : null}
      </section>

      <section id="admin-staff-form" className="admin-staff__surface" aria-labelledby="admin-staff-form-title">
        <div className="admin-staff__section-heading"><div><h3 id="admin-staff-form-title">{editingId ? 'Cập nhật nhân viên' : 'Thêm nhân viên'}</h3><p>{editingId ? `Tài khoản ${form.username}` : 'Tạo tài khoản với quyền EMPLOYEE.'}</p></div></div>
        <form className="admin-staff__form" onSubmit={submitForm}>
          <label>Tên đăng nhập<input name="username" autoComplete="username" required minLength={3} maxLength={50} pattern="[a-zA-Z0-9._-]+" value={form.username} onChange={changeForm} disabled={Boolean(editingId)} /></label>
          {!editingId ? <label>Mật khẩu tạm thời<input name="password" type="password" autoComplete="new-password" required minLength={8} maxLength={72} value={form.password} onChange={changeForm} /></label> : null}
          <label>Họ và tên<input id="admin-staff-full-name" name="fullName" autoComplete="name" required maxLength={100} value={form.fullName} onChange={changeForm} onInvalid={() => setNameError('Vui lòng nhập họ và tên nhân viên.')} aria-invalid={Boolean(nameError)} aria-describedby={nameError ? 'admin-staff-name-error' : undefined} />{nameError ? <span id="admin-staff-name-error" className="admin-staff__field-error" role="alert">{nameError}</span> : null}</label>
          <label>Email<input name="email" type="email" autoComplete="email" maxLength={255} value={form.email} onChange={changeForm} /></label>
          <label>Số điện thoại<input name="phone" type="tel" autoComplete="tel" pattern="(0[0-9]{9,10})?" value={form.phone} onChange={changeForm} /></label>
          {editingId ? <label>Trạng thái<select name="status" value={form.status} onChange={changeForm}><option value="ACTIVE">Hoạt động</option><option value="LOCKED">Đã khóa</option></select></label> : null}
          <div className="admin-staff__form-actions">
            <button className="price-admin__primary" type="submit" disabled={saving}>{saving ? 'Đang lưu…' : editingId ? 'Lưu thay đổi' : 'Tạo tài khoản'}</button>
            {editingId ? <>
              <button type="button" onClick={resetForm} disabled={saving}>Hủy sửa</button>
              <button className="admin-staff__danger" type="button" disabled={saving} onClick={deleteStaff}>Xóa vĩnh viễn</button>
            </> : null}
          </div>
        </form>
      </section>
    </div>
  </section>
}
