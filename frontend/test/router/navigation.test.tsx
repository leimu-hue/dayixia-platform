import { describe, expect, it } from 'vitest'
import { UserRole } from '@/api/types/user'
import {
  loginLandingPath,
  menuItemsForArea,
  NavArea,
  navAreaForPath,
  routedItems,
} from '@/router/navigation'

describe('navigation', () => {
  it('按路径前缀区分用户端与管理端', () => {
    expect(navAreaForPath('/')).toBe(NavArea.Workspace)
    expect(navAreaForPath('/projects/1')).toBe(NavArea.Workspace)
    expect(navAreaForPath('/admin/users')).toBe(NavArea.Admin)
    expect(navAreaForPath('/admin')).toBe(NavArea.Admin)
  })

  it('用户端菜单只包含首页与我的项目，管理员也不会混入管理目录', () => {
    const guestMenu = menuItemsForArea(NavArea.Workspace, undefined)
    expect(guestMenu.map((item) => item.name)).toEqual(['首页'])

    const userMenu = menuItemsForArea(NavArea.Workspace, UserRole.User)
    expect(userMenu.map((item) => item.name)).toEqual(['首页', '我的项目'])

    const adminMenu = menuItemsForArea(NavArea.Workspace, UserRole.Admin)
    expect(adminMenu.map((item) => item.name)).toEqual(['首页', '我的项目'])
    expect(adminMenu.every((item) => item.children === undefined)).toBe(true)
  })

  it('管理端按系统、业务、智能体平台分组，且不向普通用户开放', () => {
    expect(menuItemsForArea(NavArea.Admin, UserRole.User)).toEqual([])

    const adminMenu = menuItemsForArea(NavArea.Admin, UserRole.Admin)
    expect(adminMenu.map((item) => item.name)).toEqual(['系统管理', '业务管理', '智能体平台'])
    expect(adminMenu.map((item) => item.children?.map((child) => child.name))).toEqual([
      ['用户管理'],
      ['项目管理'],
      ['智能体管理', '模型管理', '技能管理', '渠道管理'],
    ])
    expect(menuItemsForArea(NavArea.Admin, UserRole.Admin).every((item) => item.path !== '/projects')).toBe(true)
  })

  it('登录落地页优先站内回跳地址，否则管理员进管理后台、其余进首页', () => {
    expect(loginLandingPath(UserRole.Admin, null)).toBe('/admin/users')
    expect(loginLandingPath(UserRole.User, null)).toBe('/')
    expect(loginLandingPath(undefined, null)).toBe('/')
    expect(loginLandingPath(UserRole.Admin, '/admin/skills?tab=1')).toBe('/admin/skills?tab=1')
    expect(loginLandingPath(UserRole.Admin, '//evil.example.com')).toBe('/admin/users')
    expect(loginLandingPath(UserRole.User, 'https://evil.example.com')).toBe('/')
    expect(loginLandingPath(UserRole.Admin, '/\\evil.example.com')).toBe('/admin/users')
    expect(loginLandingPath(UserRole.User, '/\t/evil.example.com')).toBe('/')
  })

  it('路由表包含所有页面叶子且不包含目录占位路径', () => {
    const paths = routedItems().map((item) => item.path)
    expect(paths).toEqual(
      expect.arrayContaining([
        '/',
        '/projects',
        '/profile',
        '/projects/start',
        '/projects/:id',
        '/admin/users',
        '/admin/projects',
        '/admin/agents',
        '/admin/agents/:id',
        '/admin/models',
        '/admin/skills',
        '/admin/channels',
      ]),
    )
    expect(paths).not.toContain('/admin/system')
    expect(paths).not.toContain('/admin/business')
    expect(paths).not.toContain('/admin/ai')
    expect(routedItems().find((item) => item.path === '/projects/:id')?.fullscreen).toBe(true)
    expect(routedItems().find((item) => item.path === '/projects/start')?.fullscreen).toBe(true)
    expect(routedItems().filter((item) => item.fullscreen).map((item) => item.path)).toEqual([
      '/projects/start',
      '/projects/:id',
    ])
  })
})
