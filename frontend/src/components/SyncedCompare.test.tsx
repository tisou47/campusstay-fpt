// @vitest-environment jsdom
import { act } from 'react'
import { createRoot, type Root } from 'react-dom/client'
import { afterEach, beforeEach, describe, expect, test } from 'vitest'
import { SyncedCompare } from './SyncedCompare'

;(globalThis as { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT = true

describe('SyncedCompare', () => {
  let host: HTMLDivElement
  let root: Root

  beforeEach(() => {
    host = document.createElement('div')
    document.body.appendChild(host)
    root = createRoot(host)
    act(() => root.render(<SyncedCompare left={{ url: 'a.jpg', caption: 'Nhận phòng' }} right={{ url: 'b.jpg', caption: 'Trả phòng' }} />))
  })
  afterEach(() => {
    act(() => root.unmount())
    host.remove()
  })

  const layers = () => [...host.querySelectorAll<HTMLElement>('[data-compare-layer]')]

  test('zooming the left frame zooms both alike', () => {
    const frame = host.querySelector<HTMLElement>('[data-compare-frame="left"]')!
    act(() => {
      frame.dispatchEvent(new WheelEvent('wheel', { deltaY: -100, bubbles: true, cancelable: true }))
    })
    const [left, right] = layers().map((l) => l.style.transform)
    expect(left).toContain('scale(1.2)')
    expect(right).toBe(left)
  })

  test('zoom stays between 1x and 6x', () => {
    const frame = host.querySelector<HTMLElement>('[data-compare-frame="right"]')!
    act(() => {
      for (let i = 0; i < 30; i++) frame.dispatchEvent(new WheelEvent('wheel', { deltaY: -100, bubbles: true, cancelable: true }))
    })
    expect(layers()[0].style.transform).toContain('scale(6)')
    act(() => {
      for (let i = 0; i < 30; i++) frame.dispatchEvent(new WheelEvent('wheel', { deltaY: 100, bubbles: true, cancelable: true }))
    })
    expect(layers()[0].style.transform).toContain('scale(1)')
  })

  test('dragging pans both and reset returns to scale(1)', () => {
    const frame = host.querySelector<HTMLElement>('[data-compare-frame="left"]')!
    act(() => {
      frame.dispatchEvent(new WheelEvent('wheel', { deltaY: -100, bubbles: true, cancelable: true }))
      frame.dispatchEvent(new MouseEvent('mousedown', { clientX: 10, clientY: 10, bubbles: true }))
      window.dispatchEvent(new MouseEvent('mousemove', { clientX: 30, clientY: 25 }))
      window.dispatchEvent(new MouseEvent('mouseup'))
    })
    expect(layers()[1].style.transform).toBe('translate(20px, 15px) scale(1.2)')
    const reset = [...host.querySelectorAll('button')].find((b) => b.textContent?.includes('Đặt lại'))!
    act(() => reset.click())
    const [a, b] = layers().map((l) => l.style.transform)
    expect(a).toMatch(/ scale\(1\)$/)
    expect(b).toBe(a)
  })
})
