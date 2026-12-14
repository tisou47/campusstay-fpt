import { test } from 'node:test'
import assert from 'node:assert/strict'
import { mkdtempSync, statSync, writeFileSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { renderDiagrams } from '../lib/diagrams.mjs'

test('diagram is not re-rendered when source hash is unchanged', () => {
  const dir = mkdtempSync(join(tmpdir(), 'hoso-dg-'))
  writeFileSync(join(dir, 'style.iuml'), 'skinparam defaultFontName Arial\n')
  writeFileSync(join(dir, 'a.puml'), '@startuml\n!pragma layout smetana\n!include style.iuml\nA -> B : hello\n@enduml\n')
  const first = renderDiagrams(dir)
  assert.deepEqual(first.rendered, ['a.puml'])
  const mtime = statSync(join(dir, 'a.png')).mtimeMs
  const second = renderDiagrams(dir)
  assert.deepEqual(second.rendered, [])
  assert.deepEqual(second.skipped, ['a.puml'])
  assert.equal(statSync(join(dir, 'a.png')).mtimeMs, mtime)
})

test('broken diagram fails with its file name', () => {
  const dir = mkdtempSync(join(tmpdir(), 'hoso-dg-'))
  writeFileSync(join(dir, 'bad.puml'), '@startuml\nfoo bar ][ baz\n@enduml\n')
  assert.throws(() => renderDiagrams(dir), /bad\.puml/)
})

test('a diagram cut at the PlantUML size limit fails instead of losing its edge', () => {
  const dir = mkdtempSync(join(tmpdir(), 'hoso-dg-'))
  writeFileSync(join(dir, 'huge.puml'), '@startuml\nskinparam dpi 3000\nA -> B : hello\n@enduml\n')
  assert.throws(() => renderDiagrams(dir), /huge\.puml.*4096/)
})
