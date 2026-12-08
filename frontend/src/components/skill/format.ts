import { SkillSourceType } from '@/api/types/skill'

/**
 * 技能展示层的纯函数：字节数、来源地址与元数据的格式化。
 *
 * 抽成独立模块而不是写在组件里，便于单测覆盖边界（0 字节、超长路径、对象型元数据）。
 */

/** 字节数转可读体积：与原型一致，KB / MB 保留一位小数 */
export function formatSkillSize(bytes: number): string {
  if (!Number.isFinite(bytes) || bytes <= 0) return '0 B'
  if (bytes < 1024) return `${Math.round(bytes)} B`
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`
  return `${(bytes / 1024 / 1024).toFixed(1)} MB`
}

/** 远程来源（GitHub / 远程地址）才支持重新同步；上传来源没有来源地址 */
export function isRemoteSkill(sourceType: SkillSourceType): boolean {
  return sourceType !== SkillSourceType.Upload
}

/** 来源地址去掉协议前缀展示：表格列宽有限，`https://` 只是噪音 */
export function shortenSourceUrl(sourceUrl: string): string {
  if (!sourceUrl) return '—'
  return sourceUrl.replace(/^https?:\/\//i, '').replace(/\/+$/, '')
}

/** 取路径最后一段：资源列表按目录分组后只显示文件名 */
export function lastPathSegment(path: string): string {
  const segments = path.split('/').filter(Boolean)
  return segments[segments.length - 1] ?? path
}

/** 取路径的目录部分：无目录时返回空串，资源列表据此分组 */
export function parentPath(path: string): string {
  const index = path.lastIndexOf('/')
  return index > 0 ? path.slice(0, index) : ''
}

/** frontmatter 元数据值转文本：对象与数组按 JSON 展示，空值显示占位符 */
export function formatMetadataValue(value: unknown): string {
  if (value === null || value === undefined || value === '') return '—'
  if (typeof value === 'string') return value
  if (typeof value === 'number' || typeof value === 'boolean') return String(value)
  try {
    return JSON.stringify(value)
  } catch {
    return String(value)
  }
}
