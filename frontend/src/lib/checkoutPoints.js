export function pointRedemptionLimit(ticketAfterPromotion, availablePoints, debtPoints) {
  if (debtPoints > 0) return 0
  const ticketAmount = Number.isFinite(ticketAfterPromotion) ? Math.max(0, ticketAfterPromotion) : 0
  const balance = Number.isFinite(availablePoints) ? Math.max(0, availablePoints) : 0
  const ticketLimit = Math.floor(ticketAmount / 2500)
  return Math.min(ticketLimit, Math.floor(balance))
}

export function validatePointUse(raw, limit) {
  const text = String(raw)
  if (!/^\d+$/.test(text)) return { valid: false, value: 0, message: 'Nhập số điểm nguyên từ 0 đến ' + limit + '.' }
  const value = Number(text)
  if (!Number.isSafeInteger(value) || value > limit) {
    return { valid: false, value: 0, message: 'Đơn này dùng tối đa ' + limit + ' điểm.' }
  }
  return { valid: true, value, message: '' }
}
