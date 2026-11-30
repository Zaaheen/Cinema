export function selectableSeat(seat) {
  return seat?.availability === 'AVAILABLE' && Number.isFinite(Number(seat.unitPrice))
    && Number(seat.unitPrice) > 0
}

export function selectedSeatTotal(seats, ids) {
  const selected = new Set(ids)
  return seats.reduce((sum, seat) => sum + (selected.has(seat.id) && selectableSeat(seat)
    ? Number(seat.unitPrice) : 0), 0)
}
