// Chuyển SVG do PlantUML xuất sang draw.io: ô, chữ, đường nối là đối tượng sửa được; hình cong thành stencil.
import { deflateRawSync } from 'node:zlib'

const REPO_RAW = 'https://raw.githubusercontent.com/tisou47/campusstay-fpt/main/docs/diagrams/'
/** Địa chỉ mở sơ đồ trên draw.io, không cần đăng nhập. Ảnh không phải sơ đồ thì trả null. */
export const drawioUrl = (png) => {
  const m = png.match(/^\.\.\/diagrams\/([\w-]+)\.png$/)
  return m && `https://app.diagrams.net/#U${encodeURIComponent(`${REPO_RAW}${m[1]}.drawio`)}`
}

const esc = (s) => s.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;')
const unesc = (s) => s.replace(/&#(\d+);/g, (_, n) => String.fromCodePoint(+n)).replace(/&#x([\da-f]+);/gi, (_, n) => String.fromCodePoint(parseInt(n, 16)))
  .replace(/&lt;/g, '<').replace(/&gt;/g, '>').replace(/&quot;/g, '"').replace(/&apos;/g, "'").replace(/&amp;/g, '&')

export function svgToDrawio(svg, name) {
  // style.iuml đặt 160 dpi; draw.io tính theo 96 dpi.
  const K = 0.6
  const n = (v) => +(v * K).toFixed(2)
  const cells = []
  const add = (value, style, geo, kind = 'vertex') =>
    cells.push(`<mxCell id="c${cells.length + 2}" value="${esc(value)}" style="${style}" ${kind}="1" parent="1">${geo}</mxCell>`)
  const box = (x, y, w, h) => `<mxGeometry x="${n(x)}" y="${n(y)}" width="${n(w)}" height="${n(h)}" as="geometry"/>`
  const color = (c) => (!c || c === 'none' || /^#(?:[\da-f]{6}00|[\da-f]{3}0)$/i.test(c) ? 'none' : c)
  let line = null
  const flush = () => {
    if (!line) return
    const [a, ...rest] = line.pts
    const b = rest.pop()
    const pt = ([x, y], as) => `<mxPoint x="${n(x)}" y="${n(y)}"${as ? ` as="${as}"` : ''}/>`
    add('', `endArrow=none;html=0;rounded=0;fillColor=none;${line.style}`, `<mxGeometry relative="1" as="geometry">${pt(a, 'sourcePoint')}${pt(b, 'targetPoint')}` +
      `${rest.length ? `<Array as="points">${rest.map((p) => pt(p)).join('')}</Array>` : ''}</mxGeometry>`, 'edge')
    line = null
  }
  const segment = (a, b, style) => {
    const end = line?.pts.at(-1)
    if (line?.style === style && Math.hypot(end[0] - a[0], end[1] - a[1]) < 0.1) line.pts.push(b)
    else { flush(); line = { style, pts: [a, b] } }
  }
  const stencil = (cmds, style) => {
    const pts = cmds.flatMap((c) => c.pts)
    const x0 = Math.min(...pts.map((p) => p[0])), y0 = Math.min(...pts.map((p) => p[1]))
    const w = Math.max(1, Math.max(...pts.map((p) => p[0])) - x0), h = Math.max(1, Math.max(...pts.map((p) => p[1])) - y0)
    const P = ([x, y], i = '') => `x${i}="${(x - x0).toFixed(2)}" y${i}="${(y - y0).toFixed(2)}"`
    const body = cmds.map((c) => c.op === 'M' ? `<move ${P(c.pts[0])}/>` : c.op === 'L' ? `<line ${P(c.pts[0])}/>`
      : c.op === 'C' ? `<curve ${c.pts.map((p, i) => P(p, i + 1)).join(' ')}/>` : c.op === 'Q' ? `<quad ${c.pts.map((p, i) => P(p, i + 1)).join(' ')}/>`
        : c.op === 'A' ? `<arc rx="${c.r[0]}" ry="${c.r[1]}" x-axis-rotation="${c.r[2]}" large-arc-flag="${c.r[3]}" sweep-flag="${c.r[4]}" ${P(c.pts[0])}/>` : '<close/>').join('')
    const xml = `<shape w="${w.toFixed(2)}" h="${h.toFixed(2)}" aspect="variable" strokewidth="inherit"><foreground><path>${body}</path><fillstroke/></foreground></shape>`
    add('', `shape=stencil(${deflateRawSync(encodeURIComponent(xml)).toString('base64')});html=0;${style}`, box(x0, y0, w, h))
  }
  const TAGS = /<(rect|ellipse|line|polygon|path|text)\b([^>]*?)(?:\/>|>([^<]*)<\/text>)/g
  for (const [, tag, attrs, inner] of svg.replace(/<title>[\s\S]*?<\/title>/g, '').matchAll(TAGS)) {
    const a = Object.fromEntries([...attrs.matchAll(/([\w-]+)="([^"]*)"/g)].map((m) => [m[1], m[2]]))
    const css = Object.fromEntries((a.style ?? '').split(';').filter(Boolean).map((s) => s.split(/:(.*)/).slice(0, 2)))
    const num = (k) => +(a[k] ?? 0)
    const stroke = color(css.stroke ?? a.stroke)
    const dash = css['stroke-dasharray'] ?? a['stroke-dasharray']
    const paint = `strokeColor=${stroke};strokeWidth=${n(+(css['stroke-width'] ?? 1.667))};` +
      (dash ? `dashed=1;fixDash=1;dashPattern=${dash.split(/[ ,]+/).map(n).join(' ')};` : '')
    const filled = (a['fill-opacity'] ?? css['fill-opacity']) === '0' ? 'none' : color(a.fill ?? css.fill)
    const fill = `fillColor=${filled};`
    if (tag === 'line') { segment([num('x1'), num('y1')], [num('x2'), num('y2')], paint); continue }
    if (tag === 'rect') {
      flush()
      const r = num('rx')
      add('', `rounded=${r ? 1 : 0};html=0;${r ? `absoluteArcSize=1;arcSize=${n(2 * r)};` : ''}${fill}${paint}`, box(num('x'), num('y'), num('width'), num('height')))
    } else if (tag === 'ellipse') {
      flush()
      add('', `ellipse;html=0;${fill}${paint}`, box(num('cx') - num('rx'), num('cy') - num('ry'), 2 * num('rx'), 2 * num('ry')))
    } else if (tag === 'text') {
      flush()
      const fs = num('font-size')
      const bold = +a['font-weight'] >= 600 || a['font-weight'] === 'bold' ? 1 : 0
      const italic = (a['font-style'] ?? css['font-style']) === 'italic' ? 2 : 0
      const under = /underline/.test(a['text-decoration'] ?? css['text-decoration'] ?? '') ? 4 : 0
      add(unesc(inner ?? ''), `text;html=0;align=left;verticalAlign=middle;spacing=0;strokeColor=none;fillColor=none;fontFamily=${a['font-family'] ?? 'Arial'};` +
        `fontSize=${n(fs)};fontStyle=${bold + italic + under};fontColor=${a.fill ?? '#000'};`, box(num('x'), num('y') - fs * 0.95, num('textLength') || fs, fs * 1.2))
    } else if (tag === 'polygon') {
      flush()
      const v = a.points.trim().split(/[ ,]+/).map(Number)
      const pts = v.flatMap((x, i) => (i % 2 ? [] : [[x, v[i + 1]]]))
      stencil([...pts.map((p, i) => ({ op: i ? 'L' : 'M', pts: [p] })), { op: 'Z', pts: [] }], fill + paint)
    } else {
      const t = a.d.match(/[A-Za-z]|-?[\d.]+(?:e-?\d+)?/g)
      const cmds = []
      let op = ''
      for (let i = 0; i < t.length;) {
        if (/[A-Za-z]/.test(t[i])) op = t[i++]
        if (!'MLCQAZ'.includes(op)) throw new Error(`${name}: lệnh vẽ ${op} chưa hỗ trợ`)
        if (op === 'Z') { cmds.push({ op, pts: [] }); continue }
        const r = op === 'A' ? t.slice(i, i += 5).map(Number) : null
        const pts = []
        for (let k = { M: 1, L: 1, C: 3, Q: 2, A: 1 }[op]; k; k--) { pts.push([+t[i], +t[i + 1]]); i += 2 }
        cmds.push({ op, pts, r })
      }
      const open = filled === 'none'
      if (open && cmds.every((c) => 'ML'.includes(c.op))) for (let i = 1; i < cmds.length; i++) { if (cmds[i].op === 'L') segment(cmds[i - 1].pts[0], cmds[i].pts[0], paint) }
      else { flush(); stencil(cmds, fill + paint) }
    }
  }
  flush()
  const [, w, h] = svg.match(/viewBox="0 0 ([\d.]+) ([\d.]+)"/).map(Number)
  return `<mxfile host="app.diagrams.net"><diagram id="${name}" name="${name}"><mxGraphModel grid="0" gridSize="10" guides="1" tooltips="1" connect="1" arrows="1" fold="1" page="1" pageScale="1" ` +
    `pageWidth="${Math.ceil(n(w))}" pageHeight="${Math.ceil(n(h))}" background="#FFFFFF" math="0" shadow="0"><root><mxCell id="0"/><mxCell id="1" parent="0"/>\n${cells.join('\n')}\n</root></mxGraphModel></diagram></mxfile>\n`
}
