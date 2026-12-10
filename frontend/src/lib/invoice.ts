/** Utility share column titles: "của bạn" only when the student reads their own invoice (slice 9 §6 item 3). */
export function shareLabels(viewer: 'student' | 'staff') {
  return viewer === 'student'
    ? { nights: 'Số đêm của bạn', amount: 'Phần của bạn' }
    : { nights: 'Số đêm của sinh viên', amount: 'Phần của sinh viên' }
}
