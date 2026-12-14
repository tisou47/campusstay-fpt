import { test } from 'node:test'
import assert from 'node:assert/strict'
import { fitImages } from '../lib/docx.mjs'

const drawing = (cx, cy) => `<w:drawing><wp:extent cx="${cx}" cy="${cy}"/><a:xfrm><a:off x="0" y="0"/><a:ext cx="${cx}" cy="${cy}"/></a:xfrm></w:drawing>`

test('an image taller than the page is scaled down keeping its shape', () => {
  const out = fitImages(drawing(3600000, 14400000)) // 10 cm × 40 cm
  assert.equal(out, drawing(1980000, 7920000)) // 22 cm high
})

test('an image that fits is left alone', () => {
  assert.equal(fitImages(drawing(3600000, 3600000)), drawing(3600000, 3600000))
})

test('pandoc extents written with a space before /> are scaled too', () => {
  const tall = '<w:drawing><wp:extent cx="3600000" cy="14400000" /><a:ext cx="3600000" cy="14400000" /></w:drawing>'
  assert.equal(fitImages(tall), '<w:drawing><wp:extent cx="1980000" cy="7920000" /><a:ext cx="1980000" cy="7920000" /></w:drawing>')
})
