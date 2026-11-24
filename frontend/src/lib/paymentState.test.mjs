import assert from 'node:assert/strict'
import test from 'node:test'
import { canRetryPayment, paymentViewState, sandboxPaymentDestination } from './paymentState.js'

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
