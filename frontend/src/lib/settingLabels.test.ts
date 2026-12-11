import { expect, test } from 'vitest'
import settingKeys from '../../../backend/src/main/java/vn/edu/fpt/campusstay/settings/SettingKey.java?raw'
import { SETTING_LABELS } from './settingLabels'

test('every backend setting has a Vietnamese label', () => {
  const keys = [...settingKeys.matchAll(/^ {4}([A-Z][A-Z0-9_]+)\(/gm)].map((m) => m[1])
  expect(keys).toContain('OVERSTAY_RATE')
  expect(keys.filter((k) => !SETTING_LABELS[k])).toEqual([])
})
