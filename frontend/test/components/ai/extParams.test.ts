import { describe, expect, it } from 'vitest'

import { countExtParams, formatExtParams, validateExtParams } from '@/components/ai/extParams'

describe('validateExtParams', () => {
  it('空白输入视为无配置', () => {
    expect(validateExtParams(undefined, 'channel')).toEqual({ ok: true, value: {} })
    expect(validateExtParams('   ', 'model')).toEqual({ ok: true, value: {} })
  })

  it('非法 JSON 直接给出原因', () => {
    const result = validateExtParams('{ "topP": 0.9', 'model')

    expect(result).toEqual({ ok: false, reason: '扩展参数不是合法 JSON' })
  })

  it('顶层必须是 JSON 对象', () => {
    expect(validateExtParams('[1, 2]', 'model')).toEqual({
      ok: false,
      reason: '扩展参数必须是 JSON 对象',
    })
    expect(validateExtParams('"text"', 'model')).toEqual({
      ok: false,
      reason: '扩展参数必须是 JSON 对象',
    })
  })

  it('合法对象原样返回解析结果', () => {
    const result = validateExtParams('{ "topP": 0.9, "nested": { "flag": true } }', 'model')

    expect(result.ok).toBe(true)
    if (result.ok) expect(result.value).toEqual({ topP: 0.9, nested: { flag: true } })
  })

  it('拒绝各作用域的保留键', () => {
    expect(validateExtParams('{ "baseURL": "x" }', 'channel')).toEqual({
      ok: false,
      reason: '扩展参数不能使用保留键：baseURL',
    })
    // 同一个键在模型作用域下不冲突，保留键按作用域区分
    expect(validateExtParams('{ "baseURL": "x" }', 'model').ok).toBe(true)
    expect(validateExtParams('{ "Temperature": 1 }', 'model')).toEqual({
      ok: false,
      reason: '扩展参数不能使用保留键：Temperature',
    })
  })

  it('拒绝凭证类字段', () => {
    expect(validateExtParams('{ "apiKey": "sk-1" }', 'model')).toEqual({
      ok: false,
      reason: '扩展参数不能包含凭证类字段：apiKey',
    })
    expect(validateExtParams('{ "nested": { "clientSecret": "s" } }', 'model')).toEqual({
      ok: false,
      reason: '扩展参数不能包含凭证类字段：clientSecret',
    })
  })

  it('键名必须合法', () => {
    expect(validateExtParams('{ "1top": 1 }', 'model')).toEqual({
      ok: false,
      reason: '扩展参数键名不合法：1top',
    })
  })

  it('拒绝 null 与不支持的取值', () => {
    expect(validateExtParams('{ "topP": null }', 'model')).toEqual({
      ok: false,
      reason: '扩展参数的值不能为 null',
    })
  })

  it('嵌套超过三层时报错', () => {
    const value = { a: { b: { c: { d: 1 } } } }

    expect(validateExtParams(JSON.stringify(value), 'model')).toEqual({
      ok: false,
      reason: '扩展参数嵌套不能超过 3 层',
    })
  })

  it('最多 32 个键', () => {
    const params: Record<string, number> = {}
    for (let index = 0; index < 33; index += 1) params[`k${index}`] = index

    expect(validateExtParams(JSON.stringify(params), 'model')).toEqual({
      ok: false,
      reason: '扩展参数最多 32 个键',
    })
  })
})

describe('formatExtParams / countExtParams', () => {
  it('无配置时回填空串', () => {
    expect(formatExtParams({})).toBe('')
    expect(countExtParams({})).toBe(0)
  })

  it('有配置时格式化为缩进 JSON', () => {
    expect(formatExtParams({ topP: 0.9 })).toBe('{\n  "topP": 0.9\n}')
    expect(countExtParams({ topP: 0.9, n: 1 })).toBe(2)
  })
})
