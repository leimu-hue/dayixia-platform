import { describe, expect, it } from 'vitest'

import {
  formatChannelExtParams,
  validateChannelExtParams,
} from '@/components/channel/extParams'

describe('validateChannelExtParams', () => {
  it('空白表示清空为对象', () => {
    expect(validateChannelExtParams('   ')).toEqual({ ok: true, value: {} })
  })

  it('接受普通对象', () => {
    expect(validateChannelExtParams('{ "sandbox": false, "retries": 3 }')).toEqual({
      ok: true,
      value: { sandbox: false, retries: 3 },
    })
  })

  it('拒绝非法 JSON 与非对象', () => {
    expect(validateChannelExtParams('{ sandbox:').ok).toBe(false)
    expect(validateChannelExtParams('[]').ok).toBe(false)
    expect(validateChannelExtParams('"text"').ok).toBe(false)
  })

  it('拒绝渠道账号保留键（不区分大小写）', () => {
    const result = validateChannelExtParams('{ "Credential": "x" }')
    expect(result).toEqual({ ok: false, reason: '扩展参数不能使用保留键：Credential' })
  })

  it('拒绝敏感键名', () => {
    const result = validateChannelExtParams('{ "accessToken": "x" }')
    expect(result).toEqual({ ok: false, reason: '扩展参数不能包含凭证类字段：accessToken' })
  })

  it('拒绝 null 与过深嵌套', () => {
    expect(validateChannelExtParams('{ "a": null }').ok).toBe(false)
    expect(validateChannelExtParams('{ "a": { "b": { "c": { "d": 1 } } } }')).toEqual({
      ok: false,
      reason: '扩展参数嵌套不能超过 3 层',
    })
  })

  it('拒绝超过 32 个键的对象', () => {
    const payload: Record<string, number> = {}
    for (let index = 0; index < 33; index += 1) payload[`k${index}`] = index
    expect(validateChannelExtParams(JSON.stringify(payload))).toEqual({
      ok: false,
      reason: '扩展参数最多 32 个键',
    })
  })
})

describe('formatChannelExtParams', () => {
  it('空对象显示为空串', () => {
    expect(formatChannelExtParams({})).toBe('')
  })

  it('有配置时格式化为缩进 JSON', () => {
    expect(formatChannelExtParams({ sandbox: false })).toBe('{\n  "sandbox": false\n}')
  })
})
