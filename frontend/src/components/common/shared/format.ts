/** 跨领域展示格式化辅助 */

/** 短日期时间：yyyy-MM-dd HH:mm:ss → MM-dd HH:mm，无值返回 — */
export function formatShortDate(value: string | null | undefined): string {
  if (!value) return '—'
  return value.length >= 16 ? value.slice(5, 16) : value.slice(5)
}
