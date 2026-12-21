/** 跨领域展示格式化辅助 */

/** 短日期时间：yyyy-MM-dd HH:mm:ss → MM-dd HH:mm，无值返回 — */
export function formatShortDate(value: string | null | undefined): string {
  if (!value) return '—'
  return value.length >= 16 ? value.slice(5, 16) : value.slice(5)
}

/** 取小写扩展名；.env 这类点开头的文件没有扩展名 */
export function extensionOf(path: string): string {
  const name = path.slice(path.lastIndexOf('/') + 1)
  const dot = name.lastIndexOf('.')
  return dot > 0 ? name.slice(dot + 1).toLowerCase() : ''
}

export interface ByteSizeFormatOptions {
  /** 去掉一位小数末尾的 .0（项目文件展示口径） */
  trimTrailingZero?: boolean
  /** 非有限值与非正数统一输出 0 B（技能资源展示口径） */
  invalidAsZero?: boolean
}

/** 字节数转可读体积：B / KB / MB，保留一位小数 */
export function formatByteSize(
  bytes: number | null | undefined,
  options: ByteSizeFormatOptions = {},
): string {
  const { trimTrailingZero = false, invalidAsZero = false } = options
  if (bytes === null || bytes === undefined) return invalidAsZero ? '0 B' : ''
  if (invalidAsZero && (!Number.isFinite(bytes) || bytes <= 0)) return '0 B'
  if (!Number.isFinite(bytes)) return ''
  if (bytes < 1024) return `${invalidAsZero ? Math.round(bytes) : bytes} B`
  const divisor = bytes < 1024 * 1024 ? 1024 : 1024 * 1024
  const unit = divisor === 1024 ? 'KB' : 'MB'
  const fixed = (bytes / divisor).toFixed(1)
  return `${trimTrailingZero ? fixed.replace(/\.0$/, '') : fixed} ${unit}`
}
