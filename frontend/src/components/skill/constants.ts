import type { SkillSourceType, SkillStatus } from '@/api/types/skill'

/**
 * 技能管理的展示口径：枚举值到中文文案的唯一映射，列表、详情与导入弹窗共用。
 */

/** 来源选项：筛选下拉与来源标签共用 */
export const SOURCE_TYPE_OPTIONS: { label: string; value: SkillSourceType }[] = [
  { label: '本地上传', value: 'UPLOAD' },
  { label: 'GitHub', value: 'GITHUB' },
  { label: '远程地址', value: 'URL' },
]

export const SOURCE_TYPE_LABELS: Record<SkillSourceType, string> = {
  UPLOAD: '本地上传',
  GITHUB: 'GitHub',
  URL: '远程地址',
}

/** 状态筛选的取值：`all` 表示不按状态过滤 */
export type StatusFilterValue = SkillStatus | 'all'

export const STATUS_OPTIONS: { label: string; value: StatusFilterValue }[] = [
  { label: '全部状态', value: 'all' },
  { label: '已启用', value: 1 },
  { label: '已停用', value: 0 },
]

/** 导入警告码文案：message 是英文技术说明，界面只展示中文口径 + 路径 */
export const IMPORT_WARNING_LABELS: Record<string, string> = {
  SKIPPED_FILE: '跳过了不支持的文件类型',
  IGNORED_SYSTEM_FILE: '忽略了系统文件',
  NAME_DIR_MISMATCH: '目录名与 frontmatter 中的 name 不一致',
  RESOURCE_OUTSIDE_BUNDLE: '资源引用超出技能包范围',
}

/** 导入允许的文件：与后端 40002 的校验口径一致 */
export const IMPORT_ACCEPT = '.zip,.md,.markdown'

/** 单文件大小上限 10 MB，前端先拦一次，避免白跑一次上传 */
export const IMPORT_MAX_BYTES = 10 * 1024 * 1024

/** 等宽字体：技能名称、来源地址、资源路径等机器可读内容统一用它 */
export const MONO_FONT_FAMILY = 'ui-monospace, SFMono-Regular, Menlo, Consolas, monospace'
