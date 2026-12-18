import { describe, expect, it } from 'vitest'

import type { SkillVersionFile } from '@/api/types/skill'
import {
  buildResourceTree,
  resourceFileKey,
  resourcePathFromKey,
  type ResourceTreeFolderNode,
} from '@/components/skill/resourceTree'

function file(path: string, size = 100): SkillVersionFile {
  return { path, size, sha256: 'hash' }
}

describe('resourceTree', () => {
  it('根目录文件平铺，目录排在文件前面并按名称排序', () => {
    const tree = buildResourceTree([
      file('README.md', 3480),
      file('AGENTS.md', 112000),
      file('rules/_template.md', 660),
    ])
    expect(tree.map((node) => node.title)).toEqual(['rules', 'AGENTS.md', 'README.md'])
    expect(tree[0]).toMatchObject({ key: 'dir:rules', isLeaf: false, selectable: false })
    const folder = tree[0] as ResourceTreeFolderNode
    expect(folder.children).toEqual([
      {
        key: 'file:rules/_template.md',
        title: '_template.md',
        isLeaf: true,
        selectable: true,
        path: 'rules/_template.md',
        size: 660,
      },
    ])
  })

  it('多级路径复用中间目录，同名不同父目录互不合并', () => {
    const tree = buildResourceTree([
      file('assets/a/icon.txt'),
      file('assets/b/icon.txt'),
      file('assets/a/deep/file.md'),
    ])
    const assets = tree[0] as ResourceTreeFolderNode
    expect(assets.path).toBe('assets')
    expect(assets.children.map((node) => node.title)).toEqual(['a', 'b'])
    const a = assets.children[0] as ResourceTreeFolderNode
    expect(a.children.map((node) => node.title)).toEqual(['deep', 'icon.txt'])
    const deep = a.children[0] as ResourceTreeFolderNode
    expect(deep.children[0]).toMatchObject({ path: 'assets/a/deep/file.md' })
  })

  it('忽略空路径段，保留原始文件路径作为选择值', () => {
    const tree = buildResourceTree([file('/rules//x.md', 12), file('', 1)])
    expect(tree).toHaveLength(1)
    const folder = tree[0] as ResourceTreeFolderNode
    expect(folder.children[0]).toMatchObject({
      key: 'file:/rules//x.md',
      path: '/rules//x.md',
    })
  })

  it('只有文件 key 能解析成资源路径', () => {
    expect(resourceFileKey('rules/a.md')).toBe('file:rules/a.md')
    expect(resourcePathFromKey(resourceFileKey('rules/a.md'))).toBe('rules/a.md')
    expect(resourcePathFromKey('dir:rules')).toBeNull()
  })
})
