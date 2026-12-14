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
