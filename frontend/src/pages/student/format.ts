import dayjs from 'dayjs'

/** "2026-12-09T13:05:00Z" → "09/12/2026 20:05" (browser time zone), as on the staff pages and in InvoiceDetail. */
export function fmtDateTime(iso: string): string {
  return dayjs(iso).format('DD/MM/YYYY HH:mm')
}
