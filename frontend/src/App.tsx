import { AppstoreOutlined, HomeOutlined, TeamOutlined } from '@ant-design/icons'
import { ProLayout, type ProLayoutProps } from '@ant-design/pro-components'
import { Avatar, Button, Dropdown, Tooltip, theme, type MenuProps } from 'antd'
import { Link, Outlet, useLocation, useNavigate } from 'react-router'
import { useAuth } from './context/AuthContext'
import styles from './App.module.css'

/** ProLayout 路由项（对外未导出，经 ProLayoutProps 索引取用） */
type MenuRoute = NonNullable<NonNullable<ProLayoutProps['route']>['routes']>[number]

/** 尚未上线的入口：禁用并给出提示，避免点了没有去处 */
const COMING_SOON_MENU: MenuRoute = {
  path: '/projects',
  name: '我的项目',
  icon: <AppstoreOutlined />,
  disabled: true,
}

/**
 * 全站唯一外壳：侧边导航 + 账号区，页面内容经 Outlet 渲染。
 * 菜单按角色生成：管理员只到管理台，普通用户与游客进工作台。
 * 内容区不留内边距，由各页面自己决定留白。
 */
export default function App() {
  const { brandMark, account, accountName } = styles
  const { user, logout } = useAuth()
  const { token } = theme.useToken()
  const location = useLocation()
  const navigate = useNavigate()

  const displayName = user ? user.nickname || user.username : ''
  const menuRoutes: MenuRoute[] =
    user?.role === 'admin'
      ? [{ path: '/admin/users', name: '用户管理', icon: <TeamOutlined /> }]
      : [{ path: '/', name: '首页', icon: <HomeOutlined /> }, COMING_SOON_MENU]

  const accountMenu: MenuProps = {
    items: [
      { key: 'profile', label: '个人中心' },
      { type: 'divider' },
      { key: 'logout', label: '退出登录' },
    ],
    onClick: ({ key }) => {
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
      title="搭一下"
      logo={
        <span className={brandMark} aria-hidden="true">
          搭
        </span>
      }
      layout="side"
      fixSiderbar
      siderWidth={240}
      location={{ pathname: location.pathname }}
      route={{ path: '/', routes: menuRoutes }}
      contentStyle={{ padding: 0 }}
      // ProLayout 会用自己的 token 覆盖 Menu 的选中态，品牌色要在这里给
      token={{
        sider: {
          colorMenuBackground: '#FFFFFF',
          colorTextMenu: '#1B2135',
          colorTextMenuItemHover: '#1B2135',
          colorTextMenuActive: '#2E5BFF',
          colorBgMenuItemHover: 'rgba(27, 33, 53, 0.05)',
          colorBgMenuItemSelected: '#EDF1FF',
          colorTextMenuSelected: '#2E5BFF',
        },
      }}
      // 个人中心不在菜单里，ProLayout 拿不到页面名，这里直接补上浏览器标题
      pageTitleRender={(props, defaultTitle) =>
        props.pathname === '/profile' ? '个人中心 - 搭一下' : (defaultTitle ?? '搭一下')
      }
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
            <Button block onClick={() => navigate('/login')}>
              登录 / 注册
            </Button>
          ),
      }}
      menuItemRender={(item, dom) =>
        item.disabled ? (
          <Tooltip title="即将上线">
            <span>{dom}</span>
          </Tooltip>
        ) : (
          <Link to={item.path ?? '/'}>{dom}</Link>
        )
      }
    >
      <Outlet />
    </ProLayout>
  )
}
