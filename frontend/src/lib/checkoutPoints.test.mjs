import assert from 'node:assert/strict'
import test from 'node:test'
import { pointRedemptionLimit, validatePointUse } from './checkoutPoints.js'

test('redemption is capped by 20% of ticket amount after promotion and wallet balance', () => {
  assert.equal(pointRedemptionLimit(30_000, 50, 0), 12)
  assert.equal(pointRedemptionLimit(30_000, 7, 0), 7)
  assert.equal(pointRedemptionLimit(30_000, 50, 1), 0)
  assert.equal(pointRedemptionLimit(0, 50, 0), 0)
})

test('point input rejects blank, fractional, negative and over-limit values', () => {
  assert.equal(validatePointUse('7', 12).valid, true)
  assert.equal(validatePointUse('0', 12).valid, true)
  for (const input of ['', '1.5', '-1', '1e2', '13']) {
    assert.equal(validatePointUse(input, 12).valid, false, input)
  }
})
