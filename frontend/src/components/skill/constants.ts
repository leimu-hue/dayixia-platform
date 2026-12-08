import { EnabledStatus } from '@/api/types/common'
import { SkillSourceType } from '@/api/types/skill'

/**
 * 技能管理的展示口径：枚举值到中文文案的唯一映射，列表、详情与导入弹窗共用。
 * 文案用 Record<枚举, string>（漏 key 编译报错），选项从同一份常量对象派生，不另手写取值。
 */

/** 来源文案：列表标签与筛选下拉共用 */
export const SOURCE_TYPE_LABELS: Record<SkillSourceType, string> = {
  [SkillSourceType.Upload]: '本地上传',
  [SkillSourceType.Github]: 'GitHub',
  [SkillSourceType.Url]: '远程地址',
}

/** 来源选项：顺序与常量对象声明顺序一致 */
export const SOURCE_TYPE_OPTIONS = Object.values(SkillSourceType).map((value) => ({
  value,
  label: SOURCE_TYPE_LABELS[value],
}))

/** 状态筛选的取值：`all` 表示不按状态过滤（UI 本地哨兵，不参与接口入参） */
export type StatusFilterValue = EnabledStatus | 'all'

export const STATUS_OPTIONS: { label: string; value: StatusFilterValue }[] = [
  { label: '全部状态', value: 'all' },
  { label: '已启用', value: EnabledStatus.Enabled },
  { label: '已停用', value: EnabledStatus.Disabled },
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

/** 技能入口文件名：后端按此名取正文，前端只用它把正文交给 Markdown 渲染（正文恒为 Markdown） */
export const SKILL_ENTRY_FILE = 'SKILL.md'
