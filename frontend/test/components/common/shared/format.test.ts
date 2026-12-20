import { describe, expect, it } from 'vitest'
import { formatShortDate } from '@/components/common/shared/format'

describe('跨领域格式化', () => {
  it('短日期时间截取为 MM-dd HH:mm，无值返回 —', () => {
    expect(formatShortDate('2026-12-14 10:31:22')).toBe('12-14 10:31')
    expect(formatShortDate('2026-12-14 10:31')).toBe('12-14 10:31')
    expect(formatShortDate(null)).toBe('—')
    expect(formatShortDate(undefined)).toBe('—')
  })
})
