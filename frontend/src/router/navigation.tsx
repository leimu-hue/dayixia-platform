import {
  AppstoreOutlined,
  ClusterOutlined,
  DeploymentUnitOutlined,
  FolderOutlined,
  HomeOutlined,
  ProjectOutlined,
  RobotOutlined,
  SettingOutlined,
  ThunderboltOutlined,
} from '@ant-design/icons'
import { lazy, type ComponentType, type ReactNode } from 'react'
import { UserRole } from '@/api/types/user'

/** 页面模块：与 React.lazy 加载器的返回值一致 */
type PageModule = { default: ComponentType }

/**
 * 懒加载页面：组件与 chunk 加载器绑在一起，菜单悬停 / 聚焦时可提前拉取（bundle-preload），
 * 首次点开时不用先等一整块加载态。
 */
function lazyPage(loader: () => Promise<PageModule>) {
  return {
    component: lazy(loader),
    /** 只预热模块，不改页面状态；失败由真正渲染时的 lazy 再处理 */
    preload: () => loader().then(() => undefined),
  }
}

const homePage = lazyPage(() => import('@/pages/home/HomePage'))
const profilePage = lazyPage(() => import('@/pages/user/ProfilePage'))
const projectListPage = lazyPage(() => import('@/pages/projects/ProjectListPage'))
const projectStartPage = lazyPage(() => import('@/pages/projects/ProjectStartPage'))
const projectWorkbenchPage = lazyPage(() => import('@/pages/projects/ProjectWorkbenchPage'))
const adminUsersPage = lazyPage(() => import('@/pages/admin/AdminUsersPage'))
const adminProjectsPage = lazyPage(() => import('@/pages/admin/AdminProjectsPage'))
const modelConfigPage = lazyPage(() => import('@/pages/admin/model-config/ModelConfigPage'))
const skillConfigPage = lazyPage(() => import('@/pages/admin/skill-config/SkillConfigPage'))
const channelConfigPage = lazyPage(() => import('@/pages/admin/channel-config/ChannelConfigPage'))
const agentConfigPage = lazyPage(() => import('@/pages/admin/agent-config/AgentConfigPage'))
const agentDetailPage = lazyPage(() => import('@/pages/admin/agent-config/AgentDetailPage'))

/**
 * 导航配置：菜单与路由的唯一事实来源。
 *
 * 一条 NavItem 同时描述侧边菜单项与页面路由——路径、名称、图标、准入角色只写一次，
 * 由 App（渲染菜单）与 router（生成 Route 与守卫）各自派生，避免两边各维护一份而漂移。
 * 目录节点带 children，只用于菜单分组，不生成页面路由。
 *
 * 后端下发菜单后，只需把 NAV_ITEMS 换成「服务端菜单 → NavItem」的映射，
 * 菜单与路由的派生逻辑都不用改。
 */

/** 访问口径：guest-未登录也可访问，其余沿用后端角色取值 */
export const NavRole = { ...UserRole, Guest: 'guest' } as const

export type NavRole = (typeof NavRole)[keyof typeof NavRole]

/** 使用场景：用户端（工作台）与管理端（管理后台）菜单分开，不按角色混排 */
export const NavArea = {
  Workspace: 'workspace',
  Admin: 'admin',
} as const

export type NavArea = (typeof NavArea)[keyof typeof NavArea]

export interface NavItem {
  /** 站内路径；目录节点使用不参与路由匹配的占位路径 */
  path: string
  /** 路由匹配路径；用于带子页面的菜单项，菜单仍使用 path */
  routePath?: string
  /** 菜单名，同时用作浏览器标题 */
  name: string
  icon?: ReactNode
  /** 页面组件；缺省表示只有菜单入口（目录节点）或暂无页面（即将上线） */
  component?: ComponentType
  /** 提前加载页面 chunk 的加载器；有 component 时由 lazyPage 一并给出 */
  preload?: () => Promise<void>
  /** 菜单可见与路由可访问的角色；缺省表示全部角色 */
  roles?: NavRole[]
  /** 有页面但不进菜单（如个人中心） */
  hidden?: boolean
  /** 菜单可见但不可进入（即将上线） */
  disabled?: boolean
  /** 独立全屏页面：不套 ProLayout 外壳，直接按顶层路由渲染（如项目工作台） */
  fullscreen?: boolean
  /** 子菜单：目录节点只做分组，不生成路由 */
  children?: NavItem[]
}

const workspaceItems: NavItem[] = [
  {
    path: '/',
    name: '首页',
    icon: <HomeOutlined />,
    ...homePage,
    roles: [NavRole.Guest, NavRole.User, NavRole.Admin],
  },
  {
    path: '/projects',
    name: '我的项目',
    icon: <AppstoreOutlined />,
    ...projectListPage,
    roles: [NavRole.User, NavRole.Admin],
  },
  {
    path: '/profile',
    name: '个人中心',
    ...profilePage,
    roles: [NavRole.User, NavRole.Admin],
    hidden: true,
  },
  {
    path: '/projects/start',
    name: '项目创建',
    ...projectStartPage,
    roles: [NavRole.User, NavRole.Admin],
    hidden: true,
    fullscreen: true,
  },
  {
    path: '/projects/:id',
    name: '项目工作台',
    ...projectWorkbenchPage,
    roles: [NavRole.User, NavRole.Admin],
    hidden: true,
    fullscreen: true,
  },
]

const adminItems: NavItem[] = [
  {
    path: '/admin/system',
    name: '系统管理',
    icon: <SettingOutlined />,
    roles: [NavRole.Admin],
    children: [
      {
        path: '/admin/users',
        name: '用户管理',
        ...adminUsersPage,
        roles: [NavRole.Admin],
      },
    ],
  },
  {
    path: '/admin/business',
    name: '业务管理',
    icon: <ProjectOutlined />,
    roles: [NavRole.Admin],
    children: [
      {
        path: '/admin/projects',
        name: '项目管理',
        icon: <FolderOutlined />,
        ...adminProjectsPage,
        roles: [NavRole.Admin],
      },
    ],
  },
  {
    path: '/admin/ai',
    name: '智能体平台',
    icon: <RobotOutlined />,
    roles: [NavRole.Admin],
    children: [
      {
        path: '/admin/agents',
        name: '智能体管理',
        icon: <RobotOutlined />,
        ...agentConfigPage,
        roles: [NavRole.Admin],
      },
      {
        path: '/admin/models',
        name: '模型管理',
        icon: <DeploymentUnitOutlined />,
        ...modelConfigPage,
        roles: [NavRole.Admin],
      },
      {
        path: '/admin/skills',
        routePath: '/admin/skills/*',
        name: '技能管理',
        icon: <ThunderboltOutlined />,
        ...skillConfigPage,
        roles: [NavRole.Admin],
      },
      {
        path: '/admin/channels',
        name: '渠道管理',
        icon: <ClusterOutlined />,
        ...channelConfigPage,
        roles: [NavRole.Admin],
      },
      {
        path: '/admin/agents/:id',
        name: '智能体详情',
        ...agentDetailPage,
        roles: [NavRole.Admin],
        hidden: true,
      },
    ],
  },
]

const NAV_ITEMS: NavItem[] = [...workspaceItems, ...adminItems]

/** 当前路径属于用户端还是管理端：/admin 前缀统一走管理端外壳 */
export function navAreaForPath(pathname: string): NavArea {
  return pathname === '/admin' || pathname.startsWith('/admin/')
    ? NavArea.Admin
    : NavArea.Workspace
}

/** 站内回跳地址解析基准：仅用于判断相对地址解析后是否仍在本站 */
const INTERNAL_REDIRECT_BASE = 'http://dayixia.invalid'

/** 只接受解析后仍为本站的相对路径，避免协议相对、反斜杠或控制字符把地址解析到其他源 */
function isSafeRedirect(raw: string | null): raw is string {
  if (!raw?.startsWith('/')) return false
  try {
    return new URL(raw, INTERNAL_REDIRECT_BASE).origin === INTERNAL_REDIRECT_BASE
  } catch {
    return false
  }
}

/** 登录后的落地页：优先站内回跳地址，否则管理员进管理后台、其余进首页 */
export function loginLandingPath(role: UserRole | undefined, rawRedirect: string | null): string {
  if (isSafeRedirect(rawRedirect)) return rawRedirect
  return role === UserRole.Admin ? '/admin/users' : '/'
}

/** 当前角色能否看到并进入该导航 */
export function canAccess(item: NavItem, role: UserRole | undefined): boolean {
  return item.roles === undefined || item.roles.includes(role ?? NavRole.Guest)
}

/** 过滤菜单树：隐藏项与无权限项剔除，子项全部不可见的目录节点整组隐藏 */
function visibleMenuItems(items: NavItem[], role: UserRole | undefined): NavItem[] {
  return items.flatMap((item) => {
    if (item.hidden || !canAccess(item, role)) return []
    if (item.children) {
      const children = visibleMenuItems(item.children, role)
      return children.length > 0 ? [{ ...item, children }] : []
    }
    return [item]
  })
}

/** 指定端的侧边菜单：按角色过滤，隐藏项不出现 */
export function menuItemsForArea(area: NavArea, role: UserRole | undefined): NavItem[] {
  return visibleMenuItems(area === NavArea.Admin ? adminItems : workspaceItems, role)
}

/** 把目录节点展开成页面节点列表 */
function flattenPages(items: NavItem[]): NavItem[] {
  return items.flatMap((item) => (item.children ? flattenPages(item.children) : [item]))
}

/** 路由表：只有带页面组件的叶子导航才生成路由 */
export function routedItems(): NavItem[] {
  return flattenPages(NAV_ITEMS).filter((item) => item.component !== undefined)
}

/**
 * 预热页面 chunk：菜单悬停 / 聚焦时调用，与页面组件共用同一份加载器（bundle-preload）。
 * 失败不提示，真正进入页面时 lazy 会重新加载并展示加载态。
 */
export function preloadPage(path: string): void {
  const item = flattenPages(NAV_ITEMS).find((entry) => entry.path === path)
  void item?.preload?.().catch(() => undefined)
}
