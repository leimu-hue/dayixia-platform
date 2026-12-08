import {
  AppstoreOutlined,
  DeploymentUnitOutlined,
  HomeOutlined,
  TeamOutlined,
  ThunderboltOutlined,
} from '@ant-design/icons'
import { lazy, type ComponentType, type ReactNode } from 'react'
import type { UserRole } from '@/api/types/user'

const HomePage = lazy(() => import('@/pages/home/HomePage'))
const ProfilePage = lazy(() => import('@/pages/user/ProfilePage'))
const AdminUsersPage = lazy(() => import('@/pages/admin/AdminUsersPage'))
const ModelConfigPage = lazy(() => import('@/pages/admin/model-config/ModelConfigPage'))
const SkillConfigPage = lazy(() => import('@/pages/admin/skill-config/SkillConfigPage'))

/**
 * 导航配置：菜单与路由的唯一事实来源。
 *
 * 一条 NavItem 同时描述侧边菜单项与页面路由——路径、名称、图标、准入角色只写一次，
 * 由 App（渲染菜单）与 router（生成 Route 与守卫）各自派生，避免两边各维护一份而漂移。
 *
 * 后端下发菜单后，只需把 NAV_ITEMS 换成「服务端菜单 → NavItem」的映射，
 * 菜单与路由的派生逻辑都不用改。
 */

/** 访问口径：guest-未登录也可访问，user-需登录，admin-需管理员 */
export type NavRole = 'guest' | UserRole

export interface NavItem {
  /** 站内路径 */
  path: string
  /** 菜单名，同时用作浏览器标题 */
  name: string
  icon?: ReactNode
  /** 页面组件；缺省表示只有菜单入口、暂无页面（即将上线） */
  component?: ComponentType
  /** 菜单可见与路由可访问的角色；缺省表示全部角色 */
  roles?: NavRole[]
  /** 有页面但不进菜单（如个人中心） */
  hidden?: boolean
  /** 菜单可见但不可进入（即将上线） */
  disabled?: boolean
}

export const NAV_ITEMS: NavItem[] = [
  { path: '/', name: '首页', icon: <HomeOutlined />, component: HomePage, roles: ['guest', 'user'] },
  {
    path: '/profile',
    name: '个人中心',
    component: ProfilePage,
    roles: ['user', 'admin'],
    hidden: true,
  },
  {
    path: '/admin/users',
    name: '用户管理',
    icon: <TeamOutlined />,
    component: AdminUsersPage,
    roles: ['admin'],
  },
  {
    path: '/admin/models',
    name: '模型管理',
    icon: <DeploymentUnitOutlined />,
    component: ModelConfigPage,
    roles: ['admin'],
  },
  {
    path: '/admin/skills',
    name: '技能管理',
    icon: <ThunderboltOutlined />,
    component: SkillConfigPage,
    roles: ['admin'],
  },
  {
    path: '/projects',
    name: '我的项目',
    icon: <AppstoreOutlined />,
    roles: ['guest', 'user'],
    disabled: true,
  },
]

/** 当前角色能否看到并进入该导航 */
export function canAccess(item: NavItem, role: UserRole | undefined): boolean {
  return item.roles === undefined || item.roles.includes(role ?? 'guest')
}

/** 侧边菜单：按角色过滤，隐藏项不出现 */
export function menuItemsForRole(role: UserRole | undefined): NavItem[] {
  return NAV_ITEMS.filter((item) => !item.hidden && canAccess(item, role))
}

/** 路由表：只有带页面组件的导航才生成路由 */
export function routedItems(): NavItem[] {
  return NAV_ITEMS.filter((item) => item.component !== undefined)
}
