import { Button, Typography } from 'antd'
import { useEffect, useRef, useState } from 'react'

type Side = { url: string | null; caption: string }
type View = { scale: number; x: number; y: number }

const START: View = { scale: 1, x: 0, y: 0 }
const MIN = 1
const MAX = 6
const STEP = 1.2

/**
 * Slice 14 spec 4.2: the check-in and check-out photo of one item side by side, zoomed (mouse wheel, 1×–6×) and
 * panned (drag) together, so the same spot is compared on both.
 */
export function SyncedCompare({ left, right }: { left: Side; right: Side }) {
  const [view, setView] = useState<View>(START)
  const frames = useRef<(HTMLDivElement | null)[]>([])

  useEffect(() => {
    // Native and non-passive, so zooming does not also scroll the drawer.
    const onWheel = (e: WheelEvent) => {
      e.preventDefault()
      setView((v) => {
        const scale = Math.min(MAX, Math.max(MIN, Math.round(v.scale * (e.deltaY < 0 ? STEP : 1 / STEP) * 100) / 100))
        return scale === MIN ? START : { ...v, scale }
      })
    }
    const els = frames.current.filter((f): f is HTMLDivElement => f !== null)
    els.forEach((f) => f.addEventListener('wheel', onWheel, { passive: false }))
    return () => els.forEach((f) => f.removeEventListener('wheel', onWheel))
  }, [])

  const startDrag = (e: React.MouseEvent) => {
    e.preventDefault()
    const from = { cx: e.clientX, cy: e.clientY, x: view.x, y: view.y }
    const move = (m: MouseEvent) => setView((v) => ({ ...v, x: from.x + m.clientX - from.cx, y: from.y + m.clientY - from.cy }))
    const up = () => {
      window.removeEventListener('mousemove', move)
      window.removeEventListener('mouseup', up)
    }
    window.addEventListener('mousemove', move)
    window.addEventListener('mouseup', up)
  }

  const transform = `translate(${view.x}px, ${view.y}px) scale(${view.scale})`
  const frame = (side: Side, name: 'left' | 'right', i: number) => (
    <div style={{ flex: 1, minWidth: 0 }}>
      <Typography.Text type="secondary">{side.caption}</Typography.Text>
      <div
        ref={(el) => { frames.current[i] = el }}
        data-compare-frame={name}
        onMouseDown={startDrag}
        style={{ height: 280, overflow: 'hidden', background: '#f5f5f5', cursor: 'grab', borderRadius: 6, marginTop: 4 }}
      >
        <div data-compare-layer style={{ width: '100%', height: '100%', transform, transformOrigin: 'center' }}>
          {side.url
            ? <img src={side.url} alt={side.caption} draggable={false} style={{ width: '100%', height: '100%', objectFit: 'contain' }} />
            : <Typography.Text type="secondary" style={{ display: 'block', padding: 16 }}>Không có ảnh</Typography.Text>}
        </div>
      </div>
    </div>
  )

  return (
    <div>
      <div style={{ display: 'flex', gap: 12 }}>
        {frame(left, 'left', 0)}
        {frame(right, 'right', 1)}
      </div>
      <div style={{ marginTop: 6, display: 'flex', gap: 8, alignItems: 'center' }}>
        <Typography.Text type="secondary">Lăn chuột để phóng to ({view.scale}×), kéo để dời.</Typography.Text>
        <Button size="small" onClick={() => setView(START)}>Đặt lại</Button>
      </div>
    </div>
  )
}
