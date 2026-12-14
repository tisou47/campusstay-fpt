// Tải pandoc và PlantUML đúng phiên bản trong tools.json, kiểm sha256. `npm run tools`.
import { createHash } from 'node:crypto'
import { existsSync, mkdirSync, readFileSync, writeFileSync } from 'node:fs'
import { execFileSync } from 'node:child_process'
import { dirname, join } from 'node:path'
import { fileURLToPath, pathToFileURL } from 'node:url'
import { unzipSync } from 'fflate'

const here = dirname(fileURLToPath(import.meta.url))
const pins = JSON.parse(readFileSync(join(here, 'tools.json'), 'utf8'))
const dir = join(here, '.tools')
const sha256 = (buf) => createHash('sha256').update(buf).digest('hex')

export function toolPaths() {
  const pandoc = process.env.PANDOC_PATH || join(dir, pins.pandoc.exe)
  const plantumlJar = join(dir, 'plantuml.jar')
  if (!existsSync(pandoc) || !existsSync(plantumlJar)) throw new Error('Thiếu pandoc hoặc PlantUML: chạy npm run tools')
  const first = execFileSync(pandoc, ['--version'], { encoding: 'utf8' }).split(/\r?\n/)[0].trim()
  if (first !== `pandoc ${pins.pandoc.version}`) throw new Error(`Cần pandoc ${pins.pandoc.version}, đang có "${first}": chạy npm run tools`)
  if (sha256(readFileSync(plantumlJar)) !== pins.plantuml.sha256) throw new Error('plantuml.jar sai checksum: chạy npm run tools')
  return { pandoc, plantumlJar, plantumlVersion: pins.plantuml.version }
}

async function download(url, expected) {
  const res = await fetch(url)
  if (!res.ok) throw new Error(`Tải ${url} lỗi ${res.status}`)
  const buf = Buffer.from(await res.arrayBuffer())
  const got = sha256(buf)
  if (got !== expected) throw new Error(`${url}: sha256 ${got}, cần ${expected}`)
  return buf
}

async function main() {
  mkdirSync(dir, { recursive: true })
  const jar = join(dir, 'plantuml.jar')
  if (!existsSync(jar) || sha256(readFileSync(jar)) !== pins.plantuml.sha256) {
    writeFileSync(jar, await download(pins.plantuml.url, pins.plantuml.sha256))
  }
  if (!existsSync(join(dir, pins.pandoc.exe))) {
    const files = unzipSync(new Uint8Array(await download(pins.pandoc.url, pins.pandoc.sha256)))
    for (const [name, data] of Object.entries(files)) {
      if (name.endsWith('/')) continue
      mkdirSync(dirname(join(dir, name)), { recursive: true })
      writeFileSync(join(dir, name), data)
    }
  }
  console.log(toolPaths())
}

if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) await main()
