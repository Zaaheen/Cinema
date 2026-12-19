const TICKET_CODE = /^T[0-9a-f]{28}$/
const BOOKING_CODE = /^CB[0-9a-f]{18}$/i

export function ticketQrPayload(ticket) {
  if (ticket?.status !== 'ISSUED' || !TICKET_CODE.test(ticket.ticketCode ?? '')) return null
  return ticket.ticketCode
}

// Mã QR duy nhất khách online xuất trình tại quầy để in vé giấy.
// Chỉ dùng mã đơn đã thanh toán; vé giấy vẫn có mã QR riêng khi in.
export function bookingQrPayload(booking) {
  if (booking?.status !== 'PAID' || !BOOKING_CODE.test(booking.bookingCode ?? '')) return null
  return booking.bookingCode
}
