/** "2026-12-09T13:05:00Z" → "09/12/2026 20:05" (browser time zone). */
export function fmtDateTime(iso: string): string {
  return new Date(iso).toLocaleString('vi-VN', { dateStyle: 'short', timeStyle: 'short' })
}
