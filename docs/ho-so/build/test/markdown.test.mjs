import { test } from 'node:test'
import assert from 'node:assert/strict'
import { parseReport, scanMarkers, checkTeamList, toPandoc } from '../lib/markdown.mjs'

const doc = `---
report: 3
title: Software Requirement Specification
campus: Ho Chi Minh City
date: December 2026
---

## Record of Changes

| Date | A*M, D | In charge | Change Description |
|---|---|---|---|
| 15/12/2026 | A | Team | First version |

## 1. Introduction

Text.
`

test('parseReport splits meta, changes and body', () => {
  const r = parseReport(doc)
  assert.equal(r.meta.report, '3')
  assert.equal(r.meta.campus, 'Ho Chi Minh City')
  assert.deepEqual(r.changes, [['15/12/2026', 'A', 'Team', 'First version']])
  assert.match(r.body, /^## 1\. Introduction/)
})

test('markers in table cells are counted and styled', () => {
  const row = '| FR-01 | x [[TEAM: T01 a]] y [[PENDING lát 32]] |'
  const m = scanMarkers(`intro\n${row}\n`, 'r3.md')
  assert.equal(m.team.length, 1)
  assert.deepEqual([m.team[0].id, m.team[0].line, m.team[0].file], ['T01', 2, 'r3.md'])
  assert.equal(m.pending.length, 1)
  assert.equal(m.pending[0].slice, '32')
  const out = toPandoc(row, { fig: 0, tab: 0 })
  assert.equal(out.match(/custom-style="Marker"/g).length, 2)
  assert.equal(out.split('\n').filter(Boolean).length, 1)
  assert.ok(out.includes('[\\[\\[TEAM: T01 a\\]\\]]{custom-style="Marker"}'))
})

test('team marker missing from list fails', () => {
  const list = '| Mã | Report |\n|---|---|\n| T01 | R1 |\n'
  const { team } = scanMarkers('a [[TEAM: T99 x]] b [[TEAM: no code]] c [[TEAM: T01 ok]]', 'r3.md')
  const errs = checkTeamList(team, list)
  assert.equal(errs.length, 2)
  assert.ok(errs.some((e) => e.includes('T99') && e.includes('r3.md:1')))
  assert.ok(errs.some((e) => e.includes('no code')))
})

test('toPandoc numbers figures and tables from the given counters and drops comments', () => {
  const counters = { fig: 2, tab: 0 }
  const out = toPandoc('![First.](a.png)\n\n<!-- src: x → 1 -->\n![Second.](b.png)\n\n| a |\n|---|\n| 1 |\n\nTable: Rules.\n', counters)
  assert.ok(out.includes('![Figure 3. First.](a.png)'))
  assert.ok(out.includes('![Figure 4. Second.](b.png)'))
  assert.ok(out.includes('Table: Table 1. Rules.'))
  assert.ok(!out.includes('src:'))
  assert.deepEqual(counters, { fig: 4, tab: 1 })
})

test('a marker wrapped in backticks is still shaded, not printed as code', () => {
  const out = toPandoc('See `[[PENDING lát 32]]` here.', { fig: 0, tab: 0 })
  assert.equal(out, 'See [\\[\\[PENDING lát 32\\]\\]]{custom-style="Marker"} here.')
})

test('a table with plain --- separators gets column widths from its content', () => {
  const md = '| ID | Requirement |\n|---|---|\n| FR-01 | The system shall sign a student in with the student code and a 6-digit email OTP sent to the school mail. |\n'
  const sep = toPandoc(md, { fig: 0, tab: 0 }).split('\n')[1]
  const [id, req] = sep.split('|').slice(1, -1).map((c) => c.length)
  assert.ok(req > id * 4, sep)
})

test('a table whose separator already sets widths is kept', () => {
  const md = '| A | B |\n|------|--|\n| x | y |\n'
  assert.equal(toPandoc(md, { fig: 0, tab: 0 }), md)
})

test('narrow code columns keep room for their longest code in a wide table', () => {
  const long = 'The system shall do a fairly long thing that needs a lot of words to describe properly here.'
  const md = `| ID | Requirement | Actor | UC | BR | Priority | Acceptance criteria |\n|---|---|---|---|---|---|---|\n| FR-06 | ${long} | Student | UC-03 | BR-HOAN-06 | Must | ${long} |\n`
  const sep = toPandoc(md, { fig: 0, tab: 0 }).split('\n')[1].split('|').slice(1, -1).map((c) => c.length)
  const total = sep.reduce((a, b) => a + b, 0)
  assert.ok(sep[0] / total >= 6 / 90, sep.join(','))
  assert.ok(sep[4] / total >= 11 / 90, sep.join(','))
  assert.ok(sep[1] > sep[0] * 2, sep.join(','))
})

test('a comment at the end of a paragraph does not glue the next paragraph to it', () => {
  assert.equal(toPandoc('One. <!-- src -->\n\nTwo.\n', { fig: 0, tab: 0 }), 'One.\n\nTwo.\n')
})

test('a commented table row disappears and the table stays whole', () => {
  const out = toPandoc('| A | B |\n|---|---|\n| 1 | x |\n<!-- | 2 | [[PENDING lát 32]] | -->\n| 3 | y |\n', { fig: 0, tab: 0 })
  assert.deepEqual(out.trim().split('\n').filter((l) => !l.startsWith('|-')), ['| A | B |', '| 1 | x |', '| 3 | y |'])
})

test('a narrow column keeps room for its longest word next to a wide one', () => {
  const out = toPandoc('| Full name | Student code | Role |\n|---|---|---|\n| Lê Thành Minh Trung | SE183752 | Member |\n', { fig: 0, tab: 0 })
  const [, code, role] = out.split('\n')[1].split('|').filter(Boolean).map((c) => c.length)
  const total = out.split('\n')[1].replace(/\|/g, '').length
  // 100 ký tự trải 16 cm: mã 8 chữ hoa cần 12 phần, "Member" cần 10.
  assert.ok(code / total >= 0.12, `${code}/${total}`)
  assert.ok(role / total >= 0.1, `${role}/${total}`)
})
