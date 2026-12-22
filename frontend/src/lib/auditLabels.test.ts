import { expect, test } from 'vitest'
import type { AuditCheck } from '../api/types'
import { AUDIT_ACTION_LABELS, AUDIT_TARGET_LABELS, ROLE_LABELS, checkSummary } from './auditLabels'

const java = import.meta.glob<string>('../../../backend/src/main/java/**/*.java', { query: '?raw', import: 'default', eager: true })
const source = (name: string) => Object.entries(java).find(([path]) => path.endsWith('/' + name))![1]
const codes = (text: string) => [...text.matchAll(/"([A-Z][A-Z0-9_]+)"/g)].map((m) => m[1])

test('every audited action has a Vietnamese label', () => {
  // The first argument of audit.record: a literal, or `cond ? "X" : "Y"`.
  const actions = Object.values(java).flatMap((s) => [...s.matchAll(/audit\.record\(([\s\S]*?)AuditTarget\./g)].flatMap((m) => codes(m[1])))
  expect(actions).toEqual(expect.arrayContaining(['STAFF_CHECKOUT_OVERSTAY', 'STAFF_CHECKOUT', 'PHOTO_STORE', 'TERM_PRICE_UPDATE']))
  expect(actions.filter((a) => !AUDIT_ACTION_LABELS[a])).toEqual([])
  // Every call was understood: none passes the action some other way.
  const calls = Object.values(java).flatMap((s) => s.match(/audit\.record\(/g) ?? []).length
  expect(actions.length).toBeGreaterThanOrEqual(calls)
})

test('audit rows written by migrations have Vietnamese labels too', () => {
  const sql = import.meta.glob<string>('../../../backend/src/main/resources/db/migration/*.sql', { query: '?raw', import: 'default', eager: true })
  // VALUES (id, at, actor, roles, 'ACTION', 'TARGET', ...
  const rows = Object.values(sql).flatMap((s) => [...s.matchAll(/VALUES \([^,]+, [^,]+, [^,]+, [^,]+, '([A-Z_]+)', '([A-Z_]+)'/g)])
  expect(rows.map((m) => m[1])).toContain('DEPOSIT_RETIRE')
  expect(rows.filter((m) => !AUDIT_ACTION_LABELS[m[1]] || !AUDIT_TARGET_LABELS[m[2]]).map((m) => m[1] + '/' + m[2])).toEqual([])
})

test('every target type and role has a Vietnamese label', () => {
  const targets = codes(source('AuditTarget.java'))
  expect(targets).toContain('PHOTO')
  expect(targets.filter((t) => !AUDIT_TARGET_LABELS[t])).toEqual([])
  const roles = source('Role.java').match(/\{([^}]*)\}/)![1].split(',').map((r) => r.trim())
  expect(roles).toContain('DORM_MANAGER')
  expect(roles.filter((r) => !ROLE_LABELS[r])).toEqual([])
})

const passed: AuditCheck = {
  id: 1, checkedAt: '2026-12-12T03:00:00Z', checkedBy: null, rowCount: 120, lastId: 130, lastHash: 'a', photoCount: 14,
  oldPhotoCount: 0, passed: true, brokenId: null, errorKind: null, badPhotos: [],
}
const bad = (n: number) => Array.from({ length: n }, (_, i) => ({ photoId: String(i), auditId: i, problem: 'CHANGED' as const }))

test('checkSummary says what is wrong and where', () => {
  expect(checkSummary(passed)).toBe('Đạt: 120 dòng, 14 ảnh')
  const failed = { ...passed, passed: false }
  expect(checkSummary({ ...failed, errorKind: 'CONTENT', brokenId: 57 })).toBe('Không đạt: nội dung bị sửa ở dòng 57')
  expect(checkSummary({ ...failed, errorKind: 'LINK', brokenId: 58 })).toBe('Không đạt: có dòng bị xóa, chèn hoặc sửa ngay trước dòng 58')
  expect(checkSummary({ ...failed, errorKind: 'TAIL', brokenId: 130 })).toBe('Không đạt: dòng 130 đã mất hoặc bị đổi')
  expect(checkSummary({ ...failed, errorKind: 'PHOTO', badPhotos: bad(2) })).toBe('Không đạt: 2 ảnh bị sửa hoặc mất')
  expect(checkSummary({ ...failed, errorKind: 'CONTENT', brokenId: 57, badPhotos: bad(1) }))
    .toBe('Không đạt: nội dung bị sửa ở dòng 57; 1 ảnh bị sửa hoặc mất')
})

test('ngày gia đình: 8 hành động và đích FAMILY_DAY có nhãn (đặc tả 6.2, máy chủ làm song song)', () => {
  const actions = ['FAMILY_DAY_CREATE', 'FAMILY_DAY_CANCEL', 'FAMILY_DAY_REGISTER', 'FAMILY_DAY_UNREGISTER',
    'GUEST_CHECK_IN', 'GUEST_CHECK_OUT', 'GUEST_CHECK_IN_UNDO', 'GUEST_PURGE']
  expect(actions.filter((a) => !AUDIT_ACTION_LABELS[a])).toEqual([])
  expect(AUDIT_TARGET_LABELS.FAMILY_DAY).toBe('Ngày gia đình')
})
