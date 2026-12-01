import assert from 'node:assert/strict'
import test from 'node:test'
import { ticketQrPayload } from './ticketQr.js'

const code = `T${'a'.repeat(28)}`

test('QR contains only a currently issued ticket code', () => {
  assert.equal(ticketQrPayload({ ticketCode: code, status: 'ISSUED' }), code)
  assert.equal(ticketQrPayload({ ticketCode: code, status: 'CANCELLED' }), null)
  assert.equal(ticketQrPayload({ ticketCode: 'eyJhbGciOiJIUzI1NiJ9.payload.signature', status: 'ISSUED' }), null)
})
