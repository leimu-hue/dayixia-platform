import { ProLayout, type ProLayoutProps } from '@ant-design/pro-components'
import { Dropdown } from 'antd'
import { Link, Outlet, useLocation, useNavigate } from 'react-router'
import { useAuth } from './context/AuthContext'

/** ProLayout 路由项（对外未导出，经 ProLayoutProps 索引取用） */
type RouteItem = NonNullable<ProLayoutProps['route']>

/** 布局路由外壳：侧边导航 + 顶部用户卡片，页面内容经 Outlet 渲染 */
export default function App() {
  const { user, logout } = useAuth()
  const location = useLocation()
  const navigate = useNavigate()

  const routes: RouteItem[] = [
    { path: '/', name: '首页' },
    { path: '/profile', name: '个人中心' },
  ]
  // 管理端入口仅管理员渲染
  if (user?.role === 'admin') routes.push({ path: '/admin/users', name: '用户管理' })

  const displayName = user ? user.nickname || user.username : ''

  return (
    <ProLayout
      title="搭一下"
      logo={false}
      layout="side"
      fixSiderbar
      siderWidth={220}
      location={{ pathname: location.pathname }}
      route={{ path: '/', routes }}
      menuItemRender={(item, dom) => <Link to={item.path ?? '/'}>{dom}</Link>}
      avatarProps={{
        size: 'small',
        src: user?.avatar || undefined,
        children: displayName.charAt(0) || '搭',
        title: displayName,
        render: (_props, dom) => (
          <Dropdown
            menu={{
              items: [
                { key: 'profile', label: '个人中心' },
                { type: 'divider' },
                { key: 'logout', label: '退出登录' },
              ],
              onClick: async ({ key }) => {
                if (key === 'profile') {
                  navigate('/profile')
                  return
                }
                if (key === 'logout') {
                  await logout()
                  navigate('/login')
                }
              },
            }}
          >
            <span style={{ cursor: 'pointer' }}>{dom}</span>
          </Dropdown>
        ),
      }}
    >
      <Outlet />
    </ProLayout>
  )
}
