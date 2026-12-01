export function promotionDiscountVnd(ticketSubtotal, promotion) {
  if (!promotion) return 0
  if (!Number.isSafeInteger(ticketSubtotal) || ticketSubtotal < 0) return NaN

  if (promotion.discountType === 'FIXED') {
    const amount = Number(promotion.discountValue)
    return Number.isSafeInteger(amount) && amount >= 0 ? Math.min(ticketSubtotal, amount) : NaN
  }
  if (promotion.discountType !== 'PERCENT') return NaN

  const match = String(promotion.discountValue).match(/^(\d+)(?:\.(\d{1,2}))?$/)
  if (!match) return NaN
  const hundredths = BigInt(match[1]) * 100n + BigInt((match[2] ?? '').padEnd(2, '0') || '0')
  if (hundredths > 10_000n) return NaN
  return Number(BigInt(ticketSubtotal) * hundredths / 10_000n)
}

export function validComboQuantity(value) {
  return /^(?:[0-9]|10)$/.test(String(value))
}
