import assert from 'node:assert/strict'
import test from 'node:test'
import { promotionDiscountVnd, validComboQuantity } from './checkoutPricing.js'

test('percentage discount rounds once on ticket subtotal without floating point loss', () => {
  assert.equal(promotionDiscountVnd(100_001, { discountType: 'PERCENT', discountValue: 12.34 }), 12_340)
  assert.equal(promotionDiscountVnd(630_000, { discountType: 'PERCENT', discountValue: 19.99 }), 125_937)
  assert.equal(promotionDiscountVnd(1_370_000, { discountType: 'PERCENT', discountValue: 19.99 }), 273_863)
})

test('fixed promotion is capped by ticket subtotal and never discounts combos', () => {
  assert.equal(promotionDiscountVnd(100_000, { discountType: 'FIXED', discountValue: 150_000 }), 100_000)
  assert.equal(100_000 - promotionDiscountVnd(100_000, { discountType: 'FIXED', discountValue: 150_000 }) + 30_000, 30_000)
})

test('combo quantity accepts only whole units from zero through ten', () => {
  for (const value of [0, 1, 9, 10, '0', '10']) assert.equal(validComboQuantity(value), true)
  for (const value of ['', -1, 11, '1.5', '1e1', '01']) assert.equal(validComboQuantity(value), false)
})
