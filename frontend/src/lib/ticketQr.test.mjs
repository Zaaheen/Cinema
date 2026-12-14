import assert from 'node:assert/strict'
import test from 'node:test'
import { bookingQrPayload, ticketQrPayload } from './ticketQr.js'

const code = `T${'a'.repeat(28)}`
const bookingCode = `CB${'a'.repeat(18)}`

test('QR contains only a currently issued ticket code', () => {
  assert.equal(ticketQrPayload({ ticketCode: code, status: 'ISSUED' }), code)
  assert.equal(ticketQrPayload({ ticketCode: code, status: 'CANCELLED' }), null)
  assert.equal(ticketQrPayload({ ticketCode: 'eyJhbGciOiJIUzI1NiJ9.payload.signature', status: 'ISSUED' }), null)
})

test('customer QR contains the paid booking code, not individual ticket codes', () => {
  assert.equal(bookingQrPayload({ bookingCode, status: 'PAID' }), bookingCode)
  assert.equal(bookingQrPayload({ bookingCode: bookingCode.toUpperCase(), status: 'PAID' }), bookingCode.toUpperCase())
  assert.equal(bookingQrPayload({ bookingCode, status: 'PENDING_PAYMENT' }), null)
  assert.equal(bookingQrPayload({ bookingCode: 'CB123', status: 'PAID' }), null)
  assert.equal(bookingQrPayload({ bookingCode: code, status: 'PAID' }), null)
})
