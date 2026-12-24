// Render sơ đồ PlantUML đã đổi. Băm nguồn lưu ở .render-hash.json để không render lại khi nguồn không đổi.
import { createHash } from 'node:crypto'
import { execFileSync } from 'node:child_process'
import { existsSync, readFileSync, readdirSync, rmSync, writeFileSync } from 'node:fs'
import { join } from 'node:path'
import { toolPaths } from '../tools.mjs'
import { svgToDrawio } from './drawio.mjs'

export function renderDiagrams(dir) {
  const { plantumlJar, plantumlVersion } = toolPaths()
  const hashFile = join(dir, '.render-hash.json')
  const hashes = existsSync(hashFile) ? JSON.parse(readFileSync(hashFile, 'utf8')) : {}
  const style = existsSync(join(dir, 'style.iuml')) ? readFileSync(join(dir, 'style.iuml'), 'utf8') : ''
  const rendered = []
  const skipped = []
  for (const f of readdirSync(dir).filter((x) => x.endsWith('.puml')).sort()) {
    const src = readFileSync(join(dir, f), 'utf8').replace(/\r\n/g, '\n')
    const hash = createHash('sha256').update(plantumlVersion + '\n' + style + '\n' + src).digest('hex')
    const png = join(dir, f.replace(/\.puml$/, '.png'))
    const drawio = join(dir, f.replace(/\.puml$/, '.drawio'))
    if (hashes[f] === hash && existsSync(png) && existsSync(drawio)) { skipped.push(f); continue }
    try {
      for (const type of ['-tpng', '-tsvg']) {
        execFileSync('java', ['-Djava.awt.headless=true', '-jar', plantumlJar, type, '-charset', 'UTF-8', '-failfast2', join(dir, f)],
          { stdio: ['ignore', 'pipe', 'pipe'] })
      }
    } catch (e) {
      throw new Error(`Sơ đồ ${f} lỗi: ${(e.stderr || e.stdout || '').toString().trim()}`)
    }
    // PlantUML cắt ảnh ở 4096px (PLANTUML_LIMIT_SIZE) mà không báo lỗi.
    const head = readFileSync(png).subarray(16, 24)
    if (head.readUInt32BE(0) >= 4096 || head.readUInt32BE(4) >= 4096) throw new Error(`Sơ đồ ${f} chạm giới hạn 4096px nên bị cắt: giảm dpi hoặc chia nhỏ`)
    const svg = join(dir, f.replace(/\.puml$/, '.svg'))
    writeFileSync(drawio, svgToDrawio(readFileSync(svg, 'utf8'), f.replace(/\.puml$/, '')))
    rmSync(svg)
    hashes[f] = hash
    rendered.push(f)
  }
  // Sơ đồ đã xóa nguồn: bỏ mục hash, ảnh PNG và file draw.io do nó sinh ra, để report không dẫn tới ảnh cũ.
  for (const f of Object.keys(hashes)) {
    if (existsSync(join(dir, f))) continue
    delete hashes[f]
    for (const ext of ['.png', '.drawio']) rmSync(join(dir, f.replace(/\.puml$/, ext)), { force: true })
  }
  const sorted = Object.fromEntries(Object.keys(hashes).sort().map((k) => [k, hashes[k]]))
  writeFileSync(hashFile, JSON.stringify(sorted, null, 2) + '\n')
  return { rendered, skipped }
}
