import assert from 'node:assert/strict'
import test from 'node:test'
import { canEditCheckout, canRetryPayment, paymentViewState, sandboxPaymentDestination } from './paymentState.js'

test('checkout accepts only the VNPAY Sandbox PAY endpoint', () => {
  assert.match(sandboxPaymentDestination('https://sandbox.vnpayment.vn/paymentv2/vpcpay.html?vnp_Amount=1000000'), /^https:\/\/sandbox\.vnpayment\.vn/)
  assert.throws(() => sandboxPaymentDestination('https://sandbox.vnpayment.vn.evil.test/paymentv2/vpcpay.html'))
  assert.throws(() => sandboxPaymentDestination('http://sandbox.vnpayment.vn/paymentv2/vpcpay.html'))
  assert.throws(() => sandboxPaymentDestination('https://sandbox.vnpayment.vn/other'))
})

test('result never reports success without a paid booking and issued ticket', () => {
  const paid = { status: 'SUCCESS', bookingStatus: 'PAID' }
  assert.equal(paymentViewState(paid, 0), 'PENDING')
  assert.equal(paymentViewState(paid, 1), 'SUCCESS')
  assert.equal(paymentViewState({ ...paid, bookingStatus: 'RECONCILIATION_REQUIRED' }, 0), 'RECONCILIATION')
  assert.equal(paymentViewState({ status: 'RECONCILIATION_REQUIRED', bookingStatus: 'PAID' }, 1), 'RECONCILIATION')
})

test('retry is offered only while the booking hold is valid', () => {
  const payment = { status: 'FAILED', bookingStatus: 'PENDING_PAYMENT', expiresAt: '2026-12-01T00:05:00Z' }
  assert.equal(canRetryPayment(payment, Date.parse('2026-12-01T00:04:59Z')), true)
  assert.equal(canRetryPayment(payment, Date.parse('2026-12-01T00:05:00Z')), false)
  assert.equal(canRetryPayment({ ...payment, bookingStatus: 'PAID' }, Date.parse('2026-12-01T00:04:00Z')), false)
})

test('checkout choices lock after any payment attempt while retry remains available', () => {
  const now = Date.parse('2026-12-01T00:04:00Z')
  const booking = { status: 'PENDING_PAYMENT', expiresAt: '2026-12-01T00:05:00Z', latestPaymentStatus: null }
  assert.equal(canEditCheckout(booking, now), true)
  assert.equal(canEditCheckout(booking, 0), false)
  assert.equal(canEditCheckout({ ...booking, latestPaymentStatus: 'PENDING' }, now), false)
  assert.equal(canEditCheckout({ ...booking, latestPaymentStatus: 'FAILED' }, now), false)
  assert.equal(canEditCheckout(booking, Date.parse(booking.expiresAt)), false)
  assert.equal(canRetryPayment({ status: 'FAILED', bookingStatus: booking.status, expiresAt: booking.expiresAt }, now), true)
})
