import type { SkillVersionFile } from '@/api/types/skill'

/** 资源树节点：目录可展开，文件可选并携带体积 */
export interface ResourceTreeFileNode {
  key: string
  title: string
  isLeaf: true
  selectable: true
  path: string
  size: number
}

export interface ResourceTreeFolderNode {
  key: string
  title: string
  isLeaf: false
  selectable: false
  path: string
  children: ResourceTreeNode[]
}

export type ResourceTreeNode = ResourceTreeFileNode | ResourceTreeFolderNode

const FILE_KEY_PREFIX = 'file:'
const FOLDER_KEY_PREFIX = 'dir:'

export function resourceFileKey(path: string): string {
  return `${FILE_KEY_PREFIX}${path}`
}

/** 只认文件 key；目录 key 返回 null，避免点目录时被当成选中文件 */
export function resourcePathFromKey(key: string): string | null {
  return key.startsWith(FILE_KEY_PREFIX) ? key.slice(FILE_KEY_PREFIX.length) : null
}

function compareResourceNodes(a: ResourceTreeNode, b: ResourceTreeNode): number {
  if (a.isLeaf !== b.isLeaf) return a.isLeaf ? 1 : -1
  return a.title.localeCompare(b.title)
}

function sortResourceTree(nodes: ResourceTreeNode[]): void {
  nodes.sort(compareResourceNodes)
  for (const node of nodes) {
    if (!node.isLeaf) sortResourceTree(node.children)
  }
}

/** 扁平资源路径按 `/` 还原成目录树，同级目录在前、按名称排序 */
export function buildResourceTree(files: SkillVersionFile[]): ResourceTreeNode[] {
  const root: ResourceTreeNode[] = []
  const folderIndex = new Map<string, ResourceTreeFolderNode>()

  for (const file of files) {
    const segments = file.path.split('/').filter(Boolean)
    const name = segments[segments.length - 1]
    if (!name) continue
    let siblings = root
    let folderPath = ''
    for (const segment of segments.slice(0, -1)) {
      folderPath = folderPath ? `${folderPath}/${segment}` : segment
      let folder = folderIndex.get(folderPath)
      if (!folder) {
        folder = {
          key: `${FOLDER_KEY_PREFIX}${folderPath}`,
          title: segment,
          isLeaf: false,
          selectable: false,
          path: folderPath,
          children: [],
        }
        folderIndex.set(folderPath, folder)
        siblings.push(folder)
      }
      siblings = folder.children
    }
    siblings.push({
      key: resourceFileKey(file.path),
      title: name,
      isLeaf: true,
      selectable: true,
      path: file.path,
      size: file.size,
    })
  }

  sortResourceTree(root)
  return root
}
