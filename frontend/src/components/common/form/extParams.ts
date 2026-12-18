/**
 * 扩展参数通用校验：形状规则与后端 `ExtParamsCodec` 保持一致，
 * 提交前就给出具体到键名的提示，用户不必等接口返回参数校验失败。
 *
 * 各领域共用同一份实现，差异只在保留键集合；调用方只传 scope。
 */

import type { ExtParams } from '@/api/types/common'

export type ExtParamsScope = 'aiChannel' | 'aiModel' | 'channelAccount'

export type ExtParamsCheck =
  | { ok: true; value: ExtParams }
  | { ok: false; reason: string }

const MAX_KEYS = 32
const MAX_LENGTH = 4096
const MAX_DEPTH = 3
const KEY_PATTERN = /^[A-Za-z][A-Za-z0-9_.-]{0,63}$/
/** 键名命中任一片段即视为凭证字段 */
const SENSITIVE_PARTS = ['key', 'token', 'secret', 'password']

/** 保留键（小写）：各领域自身字段不允许写进扩展参数 */
const RESERVED_KEYS: Record<ExtParamsScope, readonly string[]> = {
  aiChannel: ['baseurl', 'apikey', 'protocol', 'name'],
  aiModel: ['model', 'modelkey', 'temperature', 'maxtokens', 'messages', 'stream'],
  channelAccount: ['channeltype', 'accountkey', 'displayname', 'credential', 'status', 'sort'],
}

function isPlainObject(value: unknown): value is ExtParams {
  return typeof value === 'object' && value !== null && !Array.isArray(value)
}

function checkKey(key: string, scope: ExtParamsScope): string | null {
  if (!KEY_PATTERN.test(key)) return `扩展参数键名不合法：${key}`
  const lower = key.toLowerCase()
  if (SENSITIVE_PARTS.some((part) => lower.includes(part))) {
    return `扩展参数不能包含凭证类字段：${key}`
  }
  if (RESERVED_KEYS[scope].includes(lower)) return `扩展参数不能使用保留键：${key}`
  return null
}

function checkValue(value: unknown, depth: number, scope: ExtParamsScope): string | null {
  if (depth > MAX_DEPTH) return '扩展参数嵌套不能超过 3 层'
  if (value === null) return '扩展参数的值不能为 null'
  const type = typeof value
  if (type === 'string' || type === 'number' || type === 'boolean') return null
  if (Array.isArray(value)) {
    for (const item of value) {
      const problem = checkValue(item, depth + 1, scope)
      if (problem) return problem
    }
    return null
  }
  if (isPlainObject(value)) {
    for (const [key, item] of Object.entries(value)) {
      const problem = checkKey(key, scope) ?? checkValue(item, depth + 1, scope)
      if (problem) return problem
    }
    return null
  }
  return '扩展参数的值类型不支持'
}

/**
 * 校验文本框里的扩展参数。
 *
 * @param raw   文本框原文，空白表示无配置；未触碰的字段可能是 undefined
 * @param scope 保留键所属领域
 * @returns 通过时返回解析后的对象（空白为空对象），失败时返回可直接展示的原因
 */
export function validateExtParams(raw: string | undefined, scope: ExtParamsScope): ExtParamsCheck {
  const text = (raw ?? '').trim()
  if (!text) return { ok: true, value: {} }
  let parsed: unknown
  try {
    parsed = JSON.parse(text)
  } catch {
    return { ok: false, reason: '扩展参数不是合法 JSON' }
  }
  if (!isPlainObject(parsed)) return { ok: false, reason: '扩展参数必须是 JSON 对象' }
  const entries = Object.entries(parsed)
  if (entries.length > MAX_KEYS) return { ok: false, reason: '扩展参数最多 32 个键' }
  if (JSON.stringify(parsed).length > MAX_LENGTH) {
    return { ok: false, reason: '扩展参数不能超过 4096 字符' }
  }
  for (const [key, value] of entries) {
    const problem = checkKey(key, scope) ?? checkValue(value, 1, scope)
    if (problem) return { ok: false, reason: problem }
  }
  return { ok: true, value: parsed }
}

/** 把扩展参数回填到文本框：无配置时留空，有配置时格式化为缩进 JSON */
export function formatExtParams(params: ExtParams): string {
  return Object.keys(params).length > 0 ? JSON.stringify(params, null, 2) : ''
}

/** 扩展参数条目数：列表里的「扩展 N」标签与通道概览共用 */
export function countExtParams(params: ExtParams): number {
  return Object.keys(params).length
}
