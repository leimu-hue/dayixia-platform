import { lazy, Suspense, useEffect, useRef, type ReactNode } from 'react'
import { message, Spin } from 'antd'
import { BrowserRouter, Navigate, Route, Routes, useLocation } from 'react-router'
import ErrorBoundary from '@/components/common/ErrorBoundary'
import { useAuth } from '@/context/AuthContext'
import { routedItems, type NavItem } from '@/router/navigation'

// 外壳与登录页懒加载：未登录的登录首屏不下载 ProLayout（页面组件在 navigation 里懒加载）
const App = lazy(() => import('@/App'))
const LoginPage = lazy(() => import('@/pages/auth/LoginPage'))

function PageLoading() {
  return (
    <div style={{ display: 'flex', minHeight: '60vh', alignItems: 'center', justifyContent: 'center' }}>
      <Spin size="large" />
    </div>
  )
}

/** 跳转并提示：用于无权限等需要带说明的重定向 */
function RedirectWithNotice({ to, notice }: { to: string; notice: string }) {
  // StrictMode 会重复执行 effect，用 ref 保证提示只弹一次
  const shown = useRef(false)
  useEffect(() => {
    if (shown.current) return
    shown.current = true
    message.warning(notice)
  }, [notice])
  return <Navigate to={to} replace />
}

/** 需登录守卫：启动恢复完成前展示加载态，未登录跳登录页并记录目标页 */
function RequireAuth({ children }: { children: ReactNode }) {
  const { status } = useAuth()
  const location = useLocation()
  if (status === 'loading') return <PageLoading />
  if (status === 'anonymous') {
    const redirect = `${location.pathname}${location.search}`
    return <Navigate to={`/login?redirect=${encodeURIComponent(redirect)}`} replace />
  }
  return <>{children}</>
}

/** 需管理员守卫：非管理员跳回首页并提示无权限 */
function RequireAdmin({ children }: { children: ReactNode }) {
  const { user } = useAuth()
  if (user?.role !== 'admin') {
    return <RedirectWithNotice to="/" notice="无权限访问该页面" />
  }
  return <>{children}</>
}

/** 登录页专用：已登录则直接进平台 */
function GuestOnly({ children }: { children: ReactNode }) {
  const { status } = useAuth()
  if (status === 'loading') return <PageLoading />
  if (status === 'authenticated') return <Navigate to="/" replace />
  return <>{children}</>
}

/** 工作台首页：管理员的主职责是管理，直接送进管理台 */
function HomeEntry({ children }: { children: ReactNode }) {
  const { user, status } = useAuth()
  if (status === 'loading') return <PageLoading />
  if (user?.role === 'admin') return <Navigate to="/admin/users" replace />
  return <>{children}</>
}

/** 去掉导航路径的前导斜杠，供路由表生成相对子路由 */
const LEADING_SLASH = /^\//

/** 按导航配置的 roles 推导守卫：含游客=公开，含普通用户=需登录，仅管理员=需管理员 */
function guardedPage(item: NavItem): ReactNode {
  const Page = item.component
  if (!Page) return null
  const roles = item.roles ?? ['guest', 'user', 'admin']
  if (roles.includes('guest')) return <Page />
  if (roles.includes('user')) {
    return (
      <RequireAuth>
        <Page />
      </RequireAuth>
    )
  }
  return (
    <RequireAdmin>
      <Page />
    </RequireAdmin>
  )
}

export default function AppRouter() {
  return (
    <ErrorBoundary>
      <BrowserRouter>
        <Suspense fallback={<PageLoading />}>
          <Routes>
            <Route
              path="/login"
              element={
                <GuestOnly>
                  <LoginPage />
                </GuestOnly>
              }
            />
            {/* 全站共用一套外壳：菜单与路由都来自 router/navigation */}
            <Route path="/" element={<App />}>
              {routedItems().map((item) =>
                item.path === '/' ? (
                  <Route
                    key={item.path}
                    index
                    element={<HomeEntry>{guardedPage(item)}</HomeEntry>}
                  />
                ) : (
                  <Route
                    key={item.path}
                    path={item.path.replace(LEADING_SLASH, '')}
                    element={guardedPage(item)}
                  />
                ),
              )}
            </Route>
            <Route path="*" element={<Navigate to="/" replace />} />
          </Routes>
        </Suspense>
      </BrowserRouter>
    </ErrorBoundary>
  )
}
