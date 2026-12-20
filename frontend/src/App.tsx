import { LoginOutlined, SwapOutlined } from '@ant-design/icons'
import { ProLayout, type ProLayoutProps } from '@ant-design/pro-components'
import { Avatar, Button, Dropdown, Spin, Tooltip, theme, type MenuProps } from 'antd'
import { Link, Outlet, useLocation, useNavigate } from 'react-router'
import { Suspense, useEffect, useState } from 'react'
import { UserRole } from '@/api/types/user'
import { themeMenuItems } from '@/components/common/theme/ThemeSwitcher'
import PageLoading from '@/components/common/feedback/PageLoading'
import { useAuth } from '@/context/AuthContext'
import { ThemeMode, useThemeMode } from '@/context/ThemeContext'
import {
  menuItemsForArea,
  navAreaForPath,
  NavArea,
  preloadPage,
  type NavItem,
} from '@/router/navigation'
import styles from '@/App.module.css'

/** ProLayout 路由项（对外未导出，经 ProLayoutProps 索引取用） */
type MenuRoute = NonNullable<NonNullable<ProLayoutProps['route']>['routes']>[number]

/** 与 ProLayout 的移动端判定一致：窄于 768 时侧栏收进抽屉 */
const MOBILE_QUERY = '(max-width: 767px)'

/** 把导航配置转成 ProLayout 的菜单路由树，目录节点映射为子菜单 */
function toMenuRoute(item: NavItem): MenuRoute {
  return {
    path: item.path,
    name: item.name,
    ...(item.icon ? { icon: item.icon } : {}),
    ...(item.disabled ? { disabled: true } : {}),
    ...(item.children ? { routes: item.children.map(toMenuRoute) } : {}),
  }
}

/**
 * 全站唯一外壳：侧边导航 + 账号区，页面内容经 Outlet 渲染。
 * 菜单来自 router/navigation 的导航配置（与路由同源），这里只负责按角色取菜单并补上展示属性。
 * 内容区不留内边距，由各页面自己决定留白。
 */
export default function App() {
  const {
    brandMark,
    account,
    accountName,
    guestLogin,
    guestLoginText,
    navSwitch,
    navSwitchCollapsed,
    navAreaLabel,
  } = styles
  const { user, status, logout } = useAuth()
  const { mode, setMode } = useThemeMode()
  const { token } = theme.useToken()
  const location = useLocation()
  const navigate = useNavigate()

  const displayName = user ? user.nickname || user.username : ''
  const area = navAreaForPath(location.pathname)
  const inAdminArea = area === NavArea.Admin
  const menuRoutes: MenuRoute[] = menuItemsForArea(area, user?.role).map(toMenuRoute)
  // 管理员在用户端可切回管理后台；管理端统一回到用户端项目列表
  const switchTarget = inAdminArea
    ? '/projects'
    : user?.role === UserRole.Admin
      ? '/admin/users'
      : null
  const switchLabel = inAdminArea ? '进入用户端' : '返回管理后台'
  // 折叠态自己控制：ProLayout 默认在 md（768–991）折成纯图标栏，
  // 菜单看不出是什么、账号区也放不下；这里桌面端默认展开，移动端默认收起抽屉
  const [collapsed, setCollapsed] = useState(() => window.matchMedia(MOBILE_QUERY).matches)

  // 只在跨越移动端断点时同步折叠态：移动端收起抽屉、桌面端展开侧栏；
  // 桌面端的折叠/展开仍由用户通过侧栏按钮控制
  useEffect(() => {
    const media = window.matchMedia(MOBILE_QUERY)
    const sync = (event: MediaQueryListEvent) => setCollapsed(event.matches)
    media.addEventListener('change', sync)
    return () => media.removeEventListener('change', sync)
  }, [])

  // ProLayout 的菜单只在挂载时按 route.routes 生成（后续变化不重算），
  // 所以必须等登录态恢复、角色确定后再挂外壳，否则会残留访客菜单
  if (status === 'loading') {
    return (
      <div
        style={{
          display: 'flex',
          minHeight: '100vh',
          alignItems: 'center',
          justifyContent: 'center',
          background: token.colorBgLayout,
        }}
      >
        <Spin size="large" />
      </div>
    )
  }

  const accountMenu: MenuProps = {
    items: [
      { key: 'profile', label: '个人中心' },
      {
        key: 'appearance',
        label: `外观（${mode === ThemeMode.System ? '跟随系统' : mode === ThemeMode.Light ? '浅色' : '深色'}）`,
        children: themeMenuItems(mode),
      },
      { type: 'divider' },
      { key: 'logout', label: '退出登录' },
    ],
    onClick: ({ key }) => {
      if (key === ThemeMode.System || key === ThemeMode.Light || key === ThemeMode.Dark) {
        setMode(key)
        return
      }
      if (key === 'profile') {
        navigate('/profile')
        return
      }
      if (key === 'logout') {
        void logout().then(() => navigate('/login', { replace: true }))
      }
    },
  }

  return (
    <ProLayout
      // 两端菜单不同，切换使用场景时重建外壳，确保 ProLayout 按当前端的菜单路由重新生成
      key={area}
      title="搭一下"
      logo={
        <span className={brandMark} aria-hidden="true">
          搭
        </span>
      }
      layout="side"
      fixSiderbar
      siderWidth={240}
      // 折叠态由自己的 state 控制：关掉 antd Sider 的断点自动折叠，避免两套逻辑打架
      breakpoint={false}
      collapsed={collapsed}
      onCollapse={setCollapsed}
      location={{ pathname: location.pathname }}
      route={{ path: '/', routes: menuRoutes }}
      menuExtraRender={() =>
        switchTarget ? (
          <div className={`${navSwitch} ${collapsed ? navSwitchCollapsed : ''}`}>
            {collapsed ? (
              <Tooltip title={switchLabel} placement="right">
                <Button
                  type="text"
                  block
                  icon={<SwapOutlined />}
                  aria-label={switchLabel}
                  onClick={() => navigate(switchTarget)}
                />
              </Tooltip>
            ) : (
              <>
                <span className={navAreaLabel}>
                  {inAdminArea ? '管理后台' : '用户端'}
                </span>
                <Button
                  size="small"
                  block
                  icon={<SwapOutlined />}
                  onClick={() => navigate(switchTarget)}
                >
                  {switchLabel}
                </Button>
              </>
            )}
          </div>
        ) : null
      }
      contentStyle={{ padding: 0 }}
      // ProLayout 会用自己的 token 覆盖 Menu 的选中态，品牌色要在这里给
      token={{
        sider: {
          colorMenuBackground: token.colorBgContainer,
          colorTextMenu: token.colorText,
          colorTextMenuItemHover: token.colorText,
          colorTextMenuActive: token.colorLink,
          colorBgMenuItemHover: token.colorFillTertiary,
          colorBgMenuItemSelected: token.colorPrimaryBg,
          colorTextMenuSelected: token.colorLink,
        },
      }}
      // 个人中心不在菜单里，ProLayout 拿不到页面名，这里直接补上浏览器标题
      pageTitleRender={(props, defaultTitle) => {
        if (props.pathname === '/profile') return '个人中心 - 搭一下'
        return defaultTitle ?? '搭一下'
      }}
      // 账号区由 ProLayout 摆放（桌面侧栏底部、窄屏顶栏），内容自绘：
      // 它自带的 actions-avatar 容器有自己的内边距和 hover 底色，会和菜单项对不齐、叠出深灰
      avatarProps={{
        render: () =>
          user ? (
            <Dropdown trigger={['click']} placement="topLeft" menu={accountMenu}>
              <button
                type="button"
                className={account}
                aria-haspopup="menu"
                aria-label={`账号菜单：${displayName}`}
              >
                <Avatar
                  size={28}
                  src={user.avatar || undefined}
                  style={{
                    flex: 'none',
                    backgroundColor: token.colorPrimaryBg,
                    color: token.colorPrimary,
                    fontSize: 13,
                    fontWeight: 600,
                  }}
                >
                  {(displayName || '搭').charAt(0)}
                </Avatar>
                <span className={accountName}>{displayName}</span>
              </button>
            </Dropdown>
          ) : (
            <Button
              block
              className={guestLogin ?? ''}
              icon={<LoginOutlined />}
              aria-label="登录 / 注册"
              onClick={() => navigate('/login')}
            >
              <span className={guestLoginText}>登录 / 注册</span>
            </Button>
          ),
      }}
      menuItemRender={(item, dom) => {
        if (item.disabled) {
          return (
            <Tooltip title="即将上线">
              <span>{dom}</span>
            </Tooltip>
          )
        }
        const path = item.path ?? '/'
        return (
          <Link
            to={path}
            // 悬停 / 聚焦即预热页面 chunk：点开时不用先等整块加载态
            onMouseEnter={() => preloadPage(path)}
            onFocus={() => preloadPage(path)}
          >
            {dom}
          </Link>
        )
      }}
    >
      {/*
        页面 chunk 的加载态只占内容区：外壳（菜单、账号区、折叠态）保持挂载，
        不随每次路由切换整体卸载重建。
      */}
      <Suspense fallback={<PageLoading />}>
        <Outlet />
      </Suspense>
    </ProLayout>
  )
}
