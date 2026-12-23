import type { Forecast, ForecastRule } from '../api/types'
import { percent } from './dashboard'

const by = (r: ForecastRule) => (r.kind === 'SAME_SEASON' ? `theo ${r.terms.join(', ')}` : `trung bình ${r.terms.join(', ')}`)

/** "Cách tính" in sentences, with the figures that were used. */
export function forecastSteps(f: Forecast): string[] {
  const now = f.history.at(-1)
  if (!f.renewalRule || !f.freshRule || !now) return []
  const steps: string[] = []
  if (f.renewalRule.kind === 'TOTAL_ONLY') {
    steps.push(`Chưa tách được người gia hạn và người mới, nên lấy thẳng tổng số người ở (${f.renewalRule.terms.join(', ')}). Loại phòng nào đã có nhiều đơn trả tiền hơn thì lấy số đơn.`)
  } else {
    if (f.renewalPhase === 'CLOSED') {
      steps.push(`Đợt gia hạn đã đóng: lấy đúng số đơn đã trả tiền, ${f.renewals} người.`)
    } else if (f.renewalRate !== null) {
      const usual = Math.round((now.residents * f.renewalRate) / 100)
      steps.push(`Gia hạn: ${now.residents} người ở ${now.name} × ${percent(f.renewalRate)} gia hạn (${by(f.renewalRule)}) ≈ ${usual} người.${morePaid(f.renewals, usual)}`)
    }
    if (f.newPhase === 'CLOSED') {
      steps.push(`Đợt đăng ký mới đã đóng: lấy đúng số đơn đã trả tiền, ${f.fresh} người.`)
    } else {
      const fresh = f.history.filter((h) => f.freshRule!.terms.includes(h.name) && h.renewals !== null).map((h) => h.residents - h.renewals!)
      if (fresh.length > 0) {
        const usual = Math.round(fresh.reduce((a, b) => a + b, 0) / fresh.length)
        steps.push(`Người mới thường khoảng ${usual} (${by(f.freshRule)}).${morePaid(f.fresh, usual)}`)
      }
    }
  }
  const short = f.rooms.reduce((s, r) => s + r.shortBy, 0)
  if (short > 0) steps.push(`${short} người vượt số giường của loại phòng nên không tính vào số người ở.`)
  return steps
}

/** The total is counted per room type, so it passes the usual figure as soon as one type has more paid applications. */
function morePaid(final: number | null, usual: number): string {
  return final !== null && final > usual ? ` Đã có loại phòng nhiều đơn trả tiền hơn mức này, nên tính ${final} người.` : ''
}
