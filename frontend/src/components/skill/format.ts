import { SkillSourceType, SkillVersionStatus, type SkillVersion } from '@/api/types/skill'
import { formatByteSize } from '@/components/common/shared/format'

/**
 * 技能展示层的纯函数：字节数、来源地址与元数据的格式化。
 *
 * 抽成独立模块而不是写在组件里，便于单测覆盖边界（0 字节、超长路径、对象型元数据）。
 */

/** 字节数转可读体积：与原型一致，KB / MB 保留一位小数 */
export function formatSkillSize(bytes: number): string {
  return formatByteSize(bytes, { invalidAsZero: true })
}

/** 版本展示名：编辑版本显示 edit，已发布版本显示 v{revision} */
export function formatSkillVersionLabel(
  version: Pick<SkillVersion, 'revision' | 'status'>,
): string {
  return version.status === SkillVersionStatus.Edit ? 'edit' : `v${version.revision}`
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
