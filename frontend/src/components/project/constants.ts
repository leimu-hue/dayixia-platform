import { InitSource, InitStatus, type ProjectChannelOption } from '@/api/types/project'

/**
 * 项目的展示口径：来源与导入状态文案、配额、名称限制、文件预览白名单与格式化辅助集中在这里，
 * 列表、工作台与管理端抽屉共用，避免各页各写一套。
 */

export const INIT_SOURCE_LABELS: Record<InitSource, string> = {
  [InitSource.Blank]: '空白',
  [InitSource.Zip]: '压缩包',
  [InitSource.Github]: 'GitHub',
}

export const INIT_STATUS_LABELS: Record<InitStatus, string> = {
  [InitStatus.Importing]: '导入中',
  [InitStatus.Ready]: '就绪',
  [InitStatus.Failed]: '导入失败',
}

export const INIT_STATUS_COLORS: Record<InitStatus, string> = {
  [InitStatus.Importing]: 'warning',
  [InitStatus.Ready]: 'success',
  [InitStatus.Failed]: 'error',
}

/** 项目数量配额（未删除项目上限 20 个） */
export const PROJECT_LIMIT = 20
/** 项目列表页一次取全（上限 20 个，正好一页） */
export const PROJECT_PAGE_SIZE = 20

export const PROJECT_NAME_MAX_LENGTH = 64
export const PROJECT_DESCRIPTION_MAX_LENGTH = 512
/** 首页对话快捷创建项目时，取首条提示词前 30 个字符作为项目名称 */
export const QUICK_PROJECT_NAME_LENGTH = 30

/** 压缩包上传上限 50MB，与后端 40003 口径一致 */
export const PROJECT_ZIP_MAX_BYTES = 50 * 1024 * 1024

/** GitHub 公开仓库地址：https://github.com/{owner}/{repo}，允许末尾 / 与 .git */
export const GITHUB_URL_PATTERN = /^https:\/\/github\.com\/[^/\s]+\/[^/\s]+\/?$/

/** 从 GitHub 仓库地址末段取默认项目名，去掉 .git 并按名称上限截断 */
export function githubRepoName(url: string): string {
  const segment = url
    .trim()
    .split('/')
    .filter(Boolean)
    .pop()
  if (!segment) return ''
  return segment.replace(/\.git$/i, '').slice(0, PROJECT_NAME_MAX_LENGTH)
}

/** 首页快捷创建的项目名：取提示词去空白后的前 30 个字符，按码点截断避免拆坏 emoji */
export function quickProjectName(prompt: string): string {
  return Array.from(prompt.trim()).slice(0, QUICK_PROJECT_NAME_LENGTH).join('')
}

/** 选择默认入口渠道：优先 isDefault 标记，否则取首项；空列表返回 null */
export function defaultProjectChannelId(options: ProjectChannelOption[]): number | null {
  const preferred = options.find((option) => option.isDefault) ?? options[0]
  return preferred ? preferred.id : null
}

/** 试聊项目基础名称：截断展示名并按码点为重名序号预留空间，总长度不超过 64 字符 */
export function trialProjectBaseName(displayName: string): string {
  const prefix = '试聊 · '
  const sanitized = displayName.trim() || '渠道账号'
  const maxDisplayLength = PROJECT_NAME_MAX_LENGTH - ' 20'.length - Array.from(prefix).length
  return `${prefix}${Array.from(sanitized).slice(0, maxDisplayLength).join('')}`
}

/** 文本预览白名单，与接口 2.16 保持一致；不在名单内的文件不走文本预览 */
const TEXT_PREVIEW_EXTENSIONS = new Set([
  'md',
  'markdown',
  'txt',
  'json',
  'yaml',
  'yml',
  'csv',
  'tsv',
  'xml',
  'html',
  'css',
  'js',
  'ts',
  'tsx',
  'jsx',
  'java',
  'py',
  'go',
  'sql',
  'sh',
  'properties',
])

/** 图片预览白名单，与接口 2.17 保持一致（不支持 SVG） */
const IMAGE_PREVIEW_EXTENSIONS = new Set(['png', 'jpg', 'jpeg', 'gif', 'webp'])

/** 文件预览分类（UI 本地派生值） */
export const FilePreviewKind = {
  Text: 'text',
  Image: 'image',
  Unsupported: 'unsupported',
} as const

export type FilePreviewKind = (typeof FilePreviewKind)[keyof typeof FilePreviewKind]

/** 取小写扩展名；.env 这类点开头的文件没有扩展名 */
export function extensionOf(path: string): string {
  const name = path.slice(path.lastIndexOf('/') + 1)
  const dot = name.lastIndexOf('.')
  return dot > 0 ? name.slice(dot + 1).toLowerCase() : ''
}

export function isImagePath(path: string): boolean {
  return IMAGE_PREVIEW_EXTENSIONS.has(extensionOf(path))
}

/** 按后端白名单判定预览方式，未知类型走「不支持预览」提示 */
export function resolveFilePreview(path: string): FilePreviewKind {
  const extension = extensionOf(path)
  if (TEXT_PREVIEW_EXTENSIONS.has(extension)) return FilePreviewKind.Text
  if (IMAGE_PREVIEW_EXTENSIONS.has(extension)) return FilePreviewKind.Image
  return FilePreviewKind.Unsupported
}

/** 文件大小：B / KB / MB，保留一位小数并去掉 .0 */
export function formatSize(bytes: number | null | undefined): string {
  if (bytes === null || bytes === undefined) return ''
  if (bytes < 1024) return `${bytes} B`
  if (bytes < 1024 * 1024) {
    return `${(bytes / 1024).toFixed(1).replace(/\.0$/, '')} KB`
  }
  return `${(bytes / 1024 / 1024).toFixed(1).replace(/\.0$/, '')} MB`
}
