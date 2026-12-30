/**
 * URL 查询参数解析辅助：页面从地址栏还原筛选与分页时共用，保证非法值统一回落到未选择或默认值。
 */

/** 解析正整数；缺失、非数字或非安全正整数返回 null */
export function parsePositiveInt(raw: string | null | undefined): number | null {
  if (!raw || !/^\d+$/.test(raw)) return null
  const value = Number(raw)
  return Number.isSafeInteger(value) && value > 0 ? value : null
}

/** 解析正整数；缺失或非法时回落到默认值 */
export function parsePositiveIntOr(raw: string | null | undefined, fallback: number): number {
  return parsePositiveInt(raw) ?? fallback
}

/** 从 URL 读取枚举值：只接受与枚举取值完全一致的字符串，其他按未选择处理 */
export function parseEnumParam<T extends string | number>(
  raw: string | null,
  values: readonly T[],
): T | undefined {
  if (!raw) return undefined
  return values.find((value) => String(value) === raw)
}
