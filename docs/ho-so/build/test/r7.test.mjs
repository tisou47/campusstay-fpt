import { test } from 'node:test'
import assert from 'node:assert/strict'
import { cpSync, mkdtempSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { dirname, join } from 'node:path'
import { fileURLToPath } from 'node:url'
import { assembleR7 } from '../lib/r7.mjs'
import { REPORTS } from '../build.mjs'

const here = dirname(fileURLToPath(import.meta.url))

test('r7 skips missing reports and keeps roman numerals', () => {
  const dir = mkdtempSync(join(tmpdir(), 'hoso-r7-'))
  cpSync(join(here, 'fixtures', 'mini'), dir, { recursive: true })
  const { markdown, warnings, meta } = assembleR7(dir, REPORTS)
  assert.equal(meta.report, '7')
  assert.match(markdown, /^# III\. Software Requirement Specification$/m)
  assert.doesNotMatch(markdown, /^# (I|II|IV|V|VI|VII)\. /m)
  assert.equal(warnings.length, 5)
  assert.ok(warnings.some((w) => w.includes('R1')))
  assert.ok(!markdown.includes('Record of Changes'))
  // Glossary of R3 section 1 lands under Definition and Acronyms, before chapter III.
  const defAt = markdown.indexOf('# Definition and Acronyms')
  const bedAt = markdown.indexOf('| Bed | A place to sleep |')
  assert.ok(defAt >= 0 && bedAt > defAt && bedAt < markdown.indexOf('# III.'))
  // Order: front matter, chapter III, VIII, References.
  assert.ok(markdown.indexOf('# III.') < markdown.indexOf('# VIII. Conclusion'))
  assert.ok(markdown.indexOf('# VIII. Conclusion') < markdown.indexOf('# References'))
  // Figures keep running numbers across the assembled text.
  assert.ok(markdown.includes('![Figure 1. First figure.]') && markdown.includes('![Figure 2. Second figure.]'))
})
