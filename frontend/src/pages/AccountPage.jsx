import { useEffect, useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { fetchMemberProfile } from '../api/auth'
import { useAuth } from '../auth/useAuth'
import { getErrorMessage } from '../lib/errors'

const keys = ['fullName', 'email', 'phone', 'birthDate', 'gender', 'identityNumber', 'address']
const toForm = (data) => Object.fromEntries(keys.map((key) => [key, data?.[key] ?? '']))
const optional = (value) => value.trim() || null

export function AccountPage() {
  const { user, updateProfile, changePassword, logout } = useAuth()
  const navigate = useNavigate()
  const [profile, setProfile] = useState(null)
  const [form, setForm] = useState(toForm(null))
  const [loadError, setLoadError] = useState('')
  const [profileError, setProfileError] = useState('')
  const [saved, setSaved] = useState(false)
  const [saving, setSaving] = useState(false)
  const [password, setPassword] = useState({ current: '', next: '', confirm: '' })
  const [passwordError, setPasswordError] = useState('')
  const [changingPassword, setChangingPassword] = useState(false)
  const [signingOut, setSigningOut] = useState(false)

  useEffect(() => {
    let active = true
    fetchMemberProfile().then((data) => {
      if (active) { setProfile(data); setForm(toForm(data)) }
    }).catch((error) => { if (active) setLoadError(getErrorMessage(error)) })
    return () => { active = false }
  }, [])
  if (!user) return null

  const change = (key, value) => { setForm((old) => ({ ...old, [key]: value })); setSaved(false) }
  const dirty = profile && keys.some((key) => String(form[key]).trim() !== String(profile[key] ?? '').trim())
  const submitProfile = async (event) => {
    event.preventDefault()
    setProfileError(''); setSaved(false)
    if (!event.currentTarget.reportValidity() || !dirty || saving) return
    setSaving(true)
    try {
      const updated = await updateProfile({
        fullName: form.fullName.trim(), email: optional(form.email), phone: optional(form.phone),
        birthDate: form.birthDate || null, gender: optional(form.gender),
        identityNumber: optional(form.identityNumber), address: optional(form.address),
      })
      setProfile(updated); setForm(toForm(updated)); setSaved(true)
    } catch (error) { setProfileError(getErrorMessage(error)) } finally { setSaving(false) }
  }
  const submitPassword = async (event) => {
    event.preventDefault(); setPasswordError('')
    if (password.next !== password.confirm) { setPasswordError('Mật khẩu xác nhận không khớp.'); return }
    if (password.next === password.current) { setPasswordError('Mật khẩu mới phải khác mật khẩu hiện tại.'); return }
    if (!event.currentTarget.reportValidity() || changingPassword) return
    setChangingPassword(true)
    try {
      await changePassword({ currentPassword: password.current, newPassword: password.next })
      setPassword({ current: '', next: '', confirm: '' })
      navigate('/login', { replace: true, state: { passwordChanged: true } })
    } catch (error) { setPasswordError(getErrorMessage(error)) } finally { setChangingPassword(false) }
  }
  const signOut = async () => {
    if (signingOut) return
    setSigningOut(true)
    try { await logout() } finally { navigate('/login', { replace: true }) }
  }

  return <section className="mx-auto max-w-7xl px-margin-mobile py-10 lg:px-margin lg:py-14">
    <div className="flex flex-wrap items-end justify-between gap-4 border-b border-surface-container-high pb-7">
      <div><p className="text-sm font-semibold text-primary">Tài khoản Cinema</p><h1 className="mt-2 font-display-lg text-4xl font-extrabold">Hồ sơ của tôi</h1><p className="mt-2 text-on-surface-variant">Thông tin cá nhân và bảo mật tài khoản.</p></div>
      <button type="button" onClick={signOut} disabled={signingOut} className="rounded-xl border border-surface-container-highest px-4 py-2.5 font-semibold hover:border-primary disabled:opacity-50">{signingOut ? 'Đang đăng xuất…' : 'Đăng xuất'}</button>
    </div>
    {loadError ? <div className="mt-6 rounded-xl border border-error/50 p-4" role="alert">{loadError}<button className="ml-3 text-primary underline" type="button" onClick={() => window.location.reload()}>Tải lại</button></div> : null}
    {!profile && !loadError ? <p className="mt-8" role="status">Đang tải hồ sơ…</p> : null}
    {profile ? <div className="mt-8 grid gap-6 lg:grid-cols-[.8fr,1.2fr]">
      <aside className="rounded-2xl border border-surface-container-high bg-surface-container-low p-6">
        <span className="grid h-14 w-14 place-items-center rounded-full bg-primary-container text-xl font-bold text-on-primary">{(profile.fullName || profile.username || '?').slice(0, 1).toUpperCase()}</span>
        <h2 className="mt-4 font-headline-md font-bold">{profile.fullName || profile.username}</h2><p className="mt-1 text-on-surface-variant">@{profile.username}</p>
        <dl className="mt-7 space-y-4 border-t border-surface-container-high pt-5 text-body-sm"><Info label="ID tài khoản" value={profile.id} /><Info label="Mã thành viên" value={profile.memberCode} /><Info label="Email" value={profile.email} /><Info label="Số điện thoại" value={profile.phone} /></dl>
        <nav className="mt-7 grid gap-2 border-t border-surface-container-high pt-5" aria-label="Tài khoản thành viên"><AccountLink to="/member/bookings">Đơn đặt vé và vé của tôi</AccountLink><AccountLink to="/member/points">Điểm và lịch sử giao dịch</AccountLink></nav>
      </aside>
      <div className="space-y-6">
        <form className="rounded-2xl border border-surface-container-high bg-surface-container-low p-6 sm:p-7" onSubmit={submitProfile}>
          <h2 className="font-headline-md font-bold">Thông tin cá nhân</h2><p className="mt-1 text-on-surface-variant">Các trường chưa có dữ liệu có thể để trống.</p>
          <div className="mt-6 grid gap-4 sm:grid-cols-2">
            <Field id="profile-name" label="Họ và tên" value={form.fullName} onChange={(e) => change('fullName', e.target.value)} maxLength={100} required />
            <Field id="profile-email" label="Email" type="email" value={form.email} onChange={(e) => change('email', e.target.value)} maxLength={255} autoComplete="email" />
            <Field id="profile-phone" label="Số điện thoại" value={form.phone} onChange={(e) => change('phone', e.target.value)} inputMode="tel" pattern="0[0-9]{9,10}" title="Số điện thoại gồm 10 hoặc 11 chữ số, bắt đầu bằng 0" autoComplete="tel" />
            <Field id="profile-birth-date" label="Ngày sinh" type="date" value={form.birthDate} onChange={(e) => change('birthDate', e.target.value)} />
            <div><label className="mb-1.5 block font-label-md font-medium" htmlFor="profile-gender">Giới tính</label><select id="profile-gender" value={form.gender} onChange={(e) => change('gender', e.target.value)} className="account-input"><option value="">Chưa chọn</option>{form.gender && !['Nam', 'Nữ', 'Khác'].includes(form.gender) ? <option value={form.gender}>Đã lưu: {form.gender}</option> : null}<option>Nam</option><option>Nữ</option><option>Khác</option></select></div>
            <Field id="profile-identity" label="CMND/CCCD" value={form.identityNumber} onChange={(e) => change('identityNumber', e.target.value)} inputMode="numeric" pattern="[0-9]{1,20}" title="Chỉ nhập từ 1 đến 20 chữ số" maxLength={20} autoComplete="off" />
            <div className="sm:col-span-2"><Field id="profile-address" label="Địa chỉ" value={form.address} onChange={(e) => change('address', e.target.value)} maxLength={255} autoComplete="street-address" /></div>
          </div>
          <Notice error={profileError} success={saved ? 'Đã cập nhật hồ sơ.' : ''} />
          <button type="submit" className="mt-6 rounded-xl bg-primary-container px-5 py-3 font-label-lg font-bold text-on-primary disabled:opacity-50" disabled={!dirty || saving}>{saving ? 'Đang lưu…' : 'Lưu thay đổi'}</button>
        </form>
        <form className="rounded-2xl border border-surface-container-high bg-surface-container-low p-6 sm:p-7" onSubmit={submitPassword}>
          <h2 className="font-headline-md font-bold">Đổi mật khẩu</h2><p className="mt-1 text-on-surface-variant">Sau khi đổi mật khẩu, bạn cần đăng nhập lại.</p>
          <div className="mt-6 grid gap-4 sm:grid-cols-2">
            <Field id="current-password" label="Mật khẩu hiện tại" type="password" autoComplete="current-password" value={password.current} onChange={(e) => setPassword((old) => ({ ...old, current: e.target.value }))} required />
            <Field id="new-password" label="Mật khẩu mới" type="password" autoComplete="new-password" value={password.next} onChange={(e) => setPassword((old) => ({ ...old, next: e.target.value }))} minLength={8} maxLength={72} required />
            <Field id="confirm-password" label="Xác nhận mật khẩu mới" type="password" autoComplete="new-password" value={password.confirm} onChange={(e) => setPassword((old) => ({ ...old, confirm: e.target.value }))} required />
          </div>
          <Notice error={passwordError} /><button type="submit" className="mt-6 rounded-xl border border-primary px-5 py-3 font-label-lg font-bold text-primary disabled:opacity-50" disabled={changingPassword}>{changingPassword ? 'Đang đổi mật khẩu…' : 'Đổi mật khẩu'}</button>
        </form>
      </div>
    </div> : null}
  </section>
}

function Field({ id, label, type = 'text', ...props }) { return <div><label className="mb-1.5 block font-label-md font-medium" htmlFor={id}>{label}</label><input id={id} type={type} className="account-input" {...props} /></div> }
function Info({ label, value }) { return <div><dt className="text-sm text-outline">{label}</dt><dd className="mt-1 break-words text-on-surface">{value || 'Chưa cập nhật'}</dd></div> }
function AccountLink({ to, children }) { return <Link to={to} className="rounded-lg px-3 py-2 font-medium text-primary hover:bg-surface-container-high focus-visible:outline focus-visible:outline-2 focus-visible:outline-primary">{children} →</Link> }
function Notice({ error, success }) { if (!error && !success) return null; return <p className={`mt-5 rounded-lg p-3 text-sm ${error ? 'border border-error/50 bg-error-container/30 text-error' : 'bg-primary-container/15 text-primary'}`} role={error ? 'alert' : 'status'}>{error || success}</p> }
