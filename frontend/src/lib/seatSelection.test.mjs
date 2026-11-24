import assert from 'node:assert/strict'
import test from 'node:test'
import { selectableSeat, selectedSeatTotal } from './seatSelection.js'

test('seat selection uses only available seats with a backend price', () => {
  assert.equal(selectableSeat({ availability: 'AVAILABLE', unitPrice: 100000 }), true)
  assert.equal(selectableSeat({ availability: 'AVAILABLE', unitPrice: null }), false)
  assert.equal(selectableSeat({ availability: 'SOLD', unitPrice: 100000 }), false)
  assert.equal(selectableSeat({ availability: 'AVAILABLE', unitPrice: 0 }), false)
})

test('seat summary totals only selected, priced seats', () => {
  const seats = [
    { id: 1, availability: 'AVAILABLE', unitPrice: 100000 },
    { id: 2, availability: 'AVAILABLE', unitPrice: 150000 },
    { id: 3, availability: 'HELD', unitPrice: null },
  ]
  assert.equal(selectedSeatTotal(seats, [1, 2, 3]), 250000)
  assert.equal(selectedSeatTotal(seats, [2]), 150000)
})
