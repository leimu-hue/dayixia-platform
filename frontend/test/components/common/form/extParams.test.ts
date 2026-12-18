import { describe, expect, it } from 'vitest'

import { countExtParams, formatExtParams, validateExtParams } from '@/components/common/form/extParams'

describe('validateExtParams', () => {
  it('空白输入视为无配置', () => {
    expect(validateExtParams(undefined, 'aiChannel')).toEqual({ ok: true, value: {} })
    expect(validateExtParams('   ', 'aiModel')).toEqual({ ok: true, value: {} })
    expect(validateExtParams('', 'channelAccount')).toEqual({ ok: true, value: {} })
  })

  it('非法 JSON 直接给出原因', () => {
    expect(validateExtParams('{ "topP": 0.9', 'aiModel')).toEqual({
      ok: false,
      reason: '扩展参数不是合法 JSON',
    })
  })

  it('顶层必须是 JSON 对象', () => {
    expect(validateExtParams('[1, 2]', 'aiModel')).toEqual({
      ok: false,
      reason: '扩展参数必须是 JSON 对象',
    })
    expect(validateExtParams('"text"', 'aiModel')).toEqual({
      ok: false,
      reason: '扩展参数必须是 JSON 对象',
    })
  })

  it('合法对象原样返回解析结果', () => {
    const result = validateExtParams('{ "topP": 0.9, "nested": { "flag": true } }', 'aiModel')

    expect(result.ok).toBe(true)
    if (result.ok) expect(result.value).toEqual({ topP: 0.9, nested: { flag: true } })
  })

  it('拒绝各领域的保留键', () => {
    expect(validateExtParams('{ "baseURL": "x" }', 'aiChannel')).toEqual({
      ok: false,
      reason: '扩展参数不能使用保留键：baseURL',
    })
    // 同一个键在模型作用域下不冲突，保留键按领域区分
    expect(validateExtParams('{ "baseURL": "x" }', 'aiModel').ok).toBe(true)
    expect(validateExtParams('{ "Temperature": 1 }', 'aiModel')).toEqual({
      ok: false,
      reason: '扩展参数不能使用保留键：Temperature',
    })
    expect(validateExtParams('{ "Credential": "x" }', 'channelAccount')).toEqual({
      ok: false,
      reason: '扩展参数不能使用保留键：Credential',
    })
    expect(validateExtParams('{ "Credential": "x" }', 'aiModel').ok).toBe(true)
  })

  it('拒绝凭证类字段', () => {
    expect(validateExtParams('{ "apiKey": "sk-1" }', 'aiModel')).toEqual({
      ok: false,
      reason: '扩展参数不能包含凭证类字段：apiKey',
    })
    expect(validateExtParams('{ "nested": { "clientSecret": "s" } }', 'aiModel')).toEqual({
      ok: false,
      reason: '扩展参数不能包含凭证类字段：clientSecret',
    })
    expect(validateExtParams('{ "appToken": "x" }', 'channelAccount')).toEqual({
      ok: false,
      reason: '扩展参数不能包含凭证类字段：appToken',
    })
  })

  it('键名必须合法', () => {
    expect(validateExtParams('{ "1top": 1 }', 'aiModel')).toEqual({
      ok: false,
      reason: '扩展参数键名不合法：1top',
    })
  })

  it('拒绝 null', () => {
    expect(validateExtParams('{ "topP": null }', 'aiModel')).toEqual({
      ok: false,
      reason: '扩展参数的值不能为 null',
    })
  })

  it('嵌套超过三层时报错', () => {
    const value = { a: { b: { c: { d: 1 } } } }

    expect(validateExtParams(JSON.stringify(value), 'aiModel')).toEqual({
      ok: false,
      reason: '扩展参数嵌套不能超过 3 层',
    })
  })

  it('最多 32 个键', () => {
    const params: Record<string, number> = {}
    for (let index = 0; index < 33; index += 1) params[`k${index}`] = index

    expect(validateExtParams(JSON.stringify(params), 'aiModel')).toEqual({
      ok: false,
      reason: '扩展参数最多 32 个键',
    })
  })

  it('超过 4096 字符时报错', () => {
    expect(validateExtParams(JSON.stringify({ a: 'x'.repeat(5000) }), 'aiModel')).toEqual({
      ok: false,
      reason: '扩展参数不能超过 4096 字符',
    })
  })
})

describe('formatExtParams / countExtParams', () => {
  it('无配置时回填空串', () => {
    expect(formatExtParams({})).toBe('')
    expect(countExtParams({})).toBe(0)
  })

  it('有配置时格式化为缩进 JSON', () => {
    expect(formatExtParams({ topP: 0.9, n: 1 })).toBe('{\n  "topP": 0.9,\n  "n": 1\n}')
    expect(countExtParams({ topP: 0.9, n: 1 })).toBe(2)
  })
})
