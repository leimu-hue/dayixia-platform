/**
 * 文本预览的判定口径：按扩展名决定「Markdown 渲染 / 语法高亮 / 等宽纯文本」。
 *
 * 只做判定，不碰内容本身；判定不出来的一律落到 text，行为与直接用 `<pre>` 展示一致，
 * 所以新增类型不会让原本能看的文件变差。
 */

/** 预览方式 */
export const PreviewKind = {
  Markdown: 'markdown',
  Code: 'code',
  Text: 'text',
} as const

export type PreviewKind = (typeof PreviewKind)[keyof typeof PreviewKind]

/** 判定结果：code 一定带 lang，避免调用方再判一次空值 */
export type PreviewTarget =
  | { kind: typeof PreviewKind.Markdown }
  | { kind: typeof PreviewKind.Code; lang: PrismLanguage }
  | { kind: typeof PreviewKind.Text }

/** 正文类扩展名：命中后按 Markdown 渲染，不参与代码高亮 */
const MARKDOWN_EXTENSIONS = new Set(['md', 'markdown'])

/**
 * 扩展名与围栏语言 → 代码语言标识。
 *
 * 只收录确认支持的常见语言与别名（`sh` / `yml` / `ts`…），未命中的文件按纯文本展示；
 * 代码块渲染器直接用该标识展示语言标签。
 */
const LANG_BY_TOKEN = {
  bash: 'bash',
  sh: 'bash',
  shell: 'bash',
  zsh: 'bash',
  js: 'javascript',
  javascript: 'javascript',
  mjs: 'javascript',
  cjs: 'javascript',
  ts: 'typescript',
  typescript: 'typescript',
  mts: 'typescript',
  jsx: 'jsx',
  tsx: 'tsx',
  json: 'json',
  jsonc: 'json',
  py: 'python',
  python: 'python',
  java: 'java',
  go: 'go',
  rs: 'rust',
  rust: 'rust',
  rb: 'ruby',
  ruby: 'ruby',
  php: 'php',
  kt: 'kotlin',
  kotlin: 'kotlin',
  scala: 'scala',
  cs: 'csharp',
  csharp: 'csharp',
  c: 'c',
  h: 'c',
  cpp: 'cpp',
  cc: 'cpp',
  hpp: 'cpp',
  sql: 'sql',
  yml: 'yaml',
  yaml: 'yaml',
  toml: 'toml',
  ini: 'ini',
  cfg: 'ini',
  conf: 'ini',
  properties: 'properties',
  css: 'css',
  scss: 'scss',
  less: 'less',
  html: 'markup',
  htm: 'markup',
  xml: 'markup',
  svg: 'markup',
  diff: 'diff',
  patch: 'diff',
  docker: 'docker',
  dockerfile: 'docker',
  md: 'markdown',
  markdown: 'markdown',
} as const

/** 支持的代码语言标识 */
export type PrismLanguage = (typeof LANG_BY_TOKEN)[keyof typeof LANG_BY_TOKEN]

type LangToken = keyof typeof LANG_BY_TOKEN

function lookupLang(token: string): PrismLanguage | undefined {
  return Object.hasOwn(LANG_BY_TOKEN, token) ? LANG_BY_TOKEN[token as LangToken] : undefined
}

/** 取小写扩展名；`.env` 这类点开头的文件没有扩展名，返回空串由上层兜底成纯文本 */
function extensionOf(path: string): string {
  const name = path.slice(path.lastIndexOf('/') + 1)
  const dot = name.lastIndexOf('.')
  return dot > 0 ? name.slice(dot + 1).toLowerCase() : ''
}

/** 按路径判定预览方式 */
export function resolvePreview(path: string): PreviewTarget {
  const extension = extensionOf(path)
  if (MARKDOWN_EXTENSIONS.has(extension)) {
    return { kind: PreviewKind.Markdown }
  }
  const lang = lookupLang(extension)
  return lang ? { kind: PreviewKind.Code, lang } : { kind: PreviewKind.Text }
}
