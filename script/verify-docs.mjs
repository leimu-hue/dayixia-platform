import { existsSync, readdirSync, readFileSync, statSync } from 'node:fs'
import { dirname, join, relative, resolve, sep } from 'node:path'
import { fileURLToPath } from 'node:url'

const root = resolve(dirname(fileURLToPath(import.meta.url)), '..')
const activeDirs = ['docs/architecture', 'docs/constraints', 'docs/apis']
const activeStaticFiles = [
  'AGENTS.md',
  'README.md',
  'backend/AGENTS.md',
  'frontend/AGENTS.md',
  'docs/项目配置说明.md',
]
const entryFiles = ['AGENTS.md', 'README.md', 'backend/AGENTS.md', 'frontend/AGENTS.md']
const managedDirs = ['docs/architecture', 'docs/constraints']
const rootPathPrefixes = [
  'docs/',
  'backend/',
  'frontend/',
  'script/',
  'sql/',
  '.github/',
  '.opencodereview/',
]

function toPosix(path) {
  return path.split(sep).join('/')
}

function walkMarkdown(dir) {
  const absolute = join(root, dir)
  if (!existsSync(absolute)) return []
  return readdirSync(absolute, { withFileTypes: true }).flatMap((entry) => {
    const rel = toPosix(join(dir, entry.name))
    if (entry.isDirectory()) return walkMarkdown(rel)
    return entry.name.endsWith('.md') ? [rel] : []
  })
}

const activeFiles = [...new Set([...activeStaticFiles, ...activeDirs.flatMap(walkMarkdown)])].sort()
const errors = []
const referencesByFile = new Map()

function addReference(fromFile, targetPath) {
  if (!referencesByFile.has(fromFile)) referencesByFile.set(fromFile, new Set())
  referencesByFile.get(fromFile).add(resolve(root, targetPath))
}

function checkExists(fromFile, token, label) {
  const target = resolve(root, token)
  if (!existsSync(target)) {
    errors.push(`${fromFile}: ${label}指向不存在的路径 "${token}"`)
    return false
  }
  addReference(fromFile, relative(root, target))
  return true
}

for (const file of activeFiles) {
  const content = readFileSync(join(root, file), 'utf8')

  const linkPattern = /!?\[[^\]]*\]\(([^)]+)\)/g
  for (const match of content.matchAll(linkPattern)) {
    const raw = match[1].trim().replace(/^<|>$/g, '')
    if (!raw || raw.startsWith('#') || /^[a-z][a-z0-9+.-]*:/i.test(raw)) continue
    if (raw.includes('<') || raw.includes('{{') || raw.includes('${')) continue
    const target = raw.split(/\s+/)[0].split('#')[0]
    if (!target) continue
    const candidates = [resolve(dirname(join(root, file)), target), resolve(root, target)]
    const existing = candidates.find((candidate) => existsSync(candidate))
    if (!existing) {
      errors.push(`${file}: Markdown 链接指向不存在的路径 "${raw}"`)
    } else {
      addReference(file, relative(root, existing))
    }
  }

  const codePattern = /`([^`\n]+)`/g
  for (const match of content.matchAll(codePattern)) {
    let token = match[1].trim().replace(/[.,;:)\]]+$/g, '')
    if (!token) continue
    if (token === 'AGENTS.md' || token === 'README.md') {
      checkExists(file, token, '文内路径')
      continue
    }
    if (!rootPathPrefixes.some((prefix) => token.startsWith(prefix))) continue
    if (/[<*{}>$|\s]|\.\.\./.test(token)) continue
    if (token.startsWith('/') || token.includes('\\')) continue
    checkExists(file, token, '文内路径')
  }
}

const entrySet = new Set(entryFiles)
const referencedByEntry = new Set()
for (const entry of entrySet) {
  for (const target of referencesByFile.get(entry) ?? []) referencedByEntry.add(target)
}

for (const dir of managedDirs) {
  for (const file of walkMarkdown(dir)) {
    if (!referencedByEntry.has(resolve(root, file))) {
      errors.push(`${file}: 未被任何入口文档（${entryFiles.join('、')}）引用`)
    }
  }
}

if (errors.length > 0) {
  console.error(`文档校验失败，共 ${errors.length} 项：`)
  for (const error of errors) console.error(`- ${error}`)
  process.exit(1)
}

console.log(
  `文档校验通过：${activeFiles.length} 个现行文档，${entrySet.size} 个入口，` +
    `${managedDirs.reduce((sum, dir) => sum + walkMarkdown(dir).length, 0)} 个架构/约束文档均被入口引用。`,
)
