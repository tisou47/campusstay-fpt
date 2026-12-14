import { test } from 'node:test'
import assert from 'node:assert/strict'
import { lintR3 } from '../lib/lint.mjs'

const quyTac = '| BR-A-01 | x |\n| BR-A-02 | y |\n'
const good = `## 3. Business Rules
| BR-A-01 | r |
| BR-A-02 | r |
## 4. Functional Requirements
| UC-01 | Do it | Student |
| FR-01 | Shall | Student | UC-01 | BR-A-01 | Must | Given a, when b, then c. |
| FR-02 | Shall | Student | — | BR-A-02 | Should | — |
## 5. User Interface Requirements
| UI-01 | Screen | Web | Student | FR-01, FR-02 |
## 9. Requirement Traceability
| BR-A-01 | UC-01 | FR-01 | UI-01 |
| BR-A-02 | — | FR-02 | UI-01 |
`

test('a consistent report has no errors', () => {
  assert.deepEqual(lintR3(good, quyTac), [])
})

test('a BR missing from section 9 is named', () => {
  const errs = lintR3(good.replace('| BR-A-02 | — | FR-02 | UI-01 |\n', ''), quyTac)
  assert.ok(errs.some((e) => e.includes('BR-A-02') && e.includes('9')), errs.join('\n'))
})

test('section 3 must hold exactly the BR codes of quy-tac', () => {
  const errs = lintR3(good, quyTac + '| BR-A-03 | z |\n')
  assert.ok(errs.some((e) => e.includes('BR-A-03') && e.includes('3')), errs.join('\n'))
})

test('a screen without FR is an error', () => {
  const errs = lintR3(good.replace('| UI-01 | Screen | Web | Student | FR-01, FR-02 |', '| UI-01 | Screen | Web | Student | — |'), quyTac)
  assert.ok(errs.some((e) => e.includes('UI-01')), errs.join('\n'))
})

test('a Must FR needs a UC and a Given', () => {
  const errs = lintR3(good.replace('| UC-01 | BR-A-01 | Must | Given a, when b, then c. |', '| — | BR-A-01 | Must | It works. |'), quyTac)
  assert.equal(errs.filter((e) => e.includes('FR-01')).length, 2, errs.join('\n'))
})

test('a reference to an undefined id is an error', () => {
  const errs = lintR3(good.replace('Shall | Student | —', 'Shall | Student | UC-09'), quyTac)
  assert.ok(errs.some((e) => e.includes('UC-09')), errs.join('\n'))
})
