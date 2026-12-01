export function sandboxPaymentDestination(value) {
  const destination = new URL(value)
  if (destination.protocol !== 'https:' || destination.hostname !== 'sandbox.vnpayment.vn'
      || destination.pathname !== '/paymentv2/vpcpay.html' || destination.username || destination.password) {
    throw new Error('URL thanh toán không hợp lệ')
  }
  return destination.href
}

export function paymentViewState(payment, issuedTicketCount) {
  if (!payment) return 'PENDING'
  if (payment.status === 'RECONCILIATION_REQUIRED'
      || (payment.status === 'SUCCESS' && payment.bookingStatus === 'RECONCILIATION_REQUIRED')) return 'RECONCILIATION'
  if (payment.status === 'SUCCESS' && payment.bookingStatus === 'PAID' && issuedTicketCount > 0) return 'SUCCESS'
  if (['FAILED', 'CANCELLED', 'EXPIRED'].includes(payment.status)) return payment.status
  return 'PENDING'
}

export function canRetryPayment(payment, now) {
  return Boolean(payment && ['FAILED', 'CANCELLED', 'EXPIRED'].includes(payment.status)
    && payment.bookingStatus === 'PENDING_PAYMENT' && new Date(payment.expiresAt).getTime() > now)
}

export function canEditCheckout(booking, now) {
  return Boolean(booking && now > 0 && booking.status === 'PENDING_PAYMENT'
    && booking.latestPaymentStatus == null && new Date(booking.expiresAt).getTime() > now)
}
