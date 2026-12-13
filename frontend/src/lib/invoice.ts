/** Utility share column titles: "của bạn" only when the student reads their own invoice (slice 9 §6 item 3). */
export function shareLabels(viewer: 'student' | 'staff') {
  return viewer === 'student'
    ? { nights: 'Số đêm của bạn', amount: 'Phần của bạn' }
    : { nights: 'Số đêm của sinh viên', amount: 'Phần của sinh viên' }
}

/** Lát 23 (BR-BT-06): the kinds and states the server lets the accountant write off. */
export function canWriteOff(invoice: { kind: string; status: string }) {
  return ['DAMAGE', 'OVERSTAY', 'UTILITY', 'ROOM_DIFF'].includes(invoice.kind)
    && ['UNPAID', 'PARTIALLY_PAID'].includes(invoice.status)
}
