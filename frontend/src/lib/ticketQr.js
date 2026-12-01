const TICKET_CODE = /^T[0-9a-f]{28}$/

export function ticketQrPayload(ticket) {
  if (ticket?.status !== 'ISSUED' || !TICKET_CODE.test(ticket.ticketCode ?? '')) return null
  return ticket.ticketCode
}
