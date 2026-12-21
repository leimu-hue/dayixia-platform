import { lazy, Suspense, useEffect, useRef, type ReactNode } from 'react'
import { App as AntdApp } from 'antd'
import { BrowserRouter, Navigate, Route, Routes, useLocation } from 'react-router'
import { UserRole } from '@/api/types/user'
import ErrorBoundary from '@/components/common/feedback/ErrorBoundary'
import PageLoading from '@/components/common/feedback/PageLoading'
import { useAuth } from '@/context/AuthContext'
import { loginLandingPath, NavRole, routedItems, type NavItem } from '@/router/navigation'

// 外壳与登录页懒加载：未登录的登录首屏不下载 ProLayout（页面组件在 navigation 里懒加载）
const App = lazy(() => import('@/App'))
const LoginPage = lazy(() => import('@/pages/auth/LoginPage'))

/** 跳转并提示：用于无权限等需要带说明的重定向 */
function RedirectWithNotice({ to, notice }: { to: string; notice: string }) {
  const { message } = AntdApp.useApp()
  // StrictMode 会重复执行 effect，用 ref 保证提示只弹一次
  const shown = useRef(false)
  useEffect(() => {
    if (shown.current) return
    shown.current = true
    message.warning(notice)
  }, [notice, message])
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

/** 需管理员守卫：未登录跳登录页并记录目标页，非管理员跳回首页并提示无权限 */
export function RequireAdmin({ children }: { children: ReactNode }) {
  const { status, user } = useAuth()
  const location = useLocation()
  if (status === 'loading') return <PageLoading />
  if (status === 'anonymous') {
    const redirect = `${location.pathname}${location.search}`
    return <Navigate to={`/login?redirect=${encodeURIComponent(redirect)}`} replace />
  }
  if (user?.role !== UserRole.Admin) {
    return <RedirectWithNotice to="/" notice="无权限访问该页面" />
  }
  return <>{children}</>
}

/** 登录页专用：已登录则按回跳地址或角色默认落地页进入平台 */
export function GuestOnly({ children }: { children: ReactNode }) {
  const { status, user } = useAuth()
  const location = useLocation()
  if (status === 'loading') return <PageLoading />
  if (status === 'authenticated') {
    const redirect = new URLSearchParams(location.search).get('redirect')
    return <Navigate to={loginLandingPath(user?.role, redirect)} replace />
  }
  return <>{children}</>
}

/** 去掉导航路径的前导斜杠，供路由表生成相对子路由 */
const LEADING_SLASH = /^\//

/** 按导航配置的 roles 推导守卫：含游客=公开，含普通用户=需登录，仅管理员=需管理员 */
function guardedPage(item: NavItem): ReactNode {
  const Page = item.component
  if (!Page) return null
  const roles = item.roles ?? [NavRole.Guest, NavRole.User, NavRole.Admin]
  if (roles.includes(NavRole.Guest)) return <Page />
  if (roles.includes(NavRole.User)) {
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
            <Route path="/admin" element={<Navigate to="/admin/users" replace />} />
            {/* 独立全屏页面（如项目工作台）不套 ProLayout 外壳，仍复用同一份登录守卫 */}
            {routedItems()
              .filter((item) => item.fullscreen)
              .map((item) => (
                <Route
                  key={item.path}
                  path={(item.routePath ?? item.path).replace(LEADING_SLASH, '')}
                  element={guardedPage(item)}
                />
              ))}
            {/* 其余页面共用 ProLayout 外壳：菜单与路由都来自 router/navigation */}
            <Route path="/" element={<App />}>
              {routedItems()
                .filter((item) => !item.fullscreen)
                .map((item) =>
                  item.path === '/' ? (
                    <Route key={item.path} index element={guardedPage(item)} />
                  ) : (
                    <Route
                      key={item.path}
                      path={(item.routePath ?? item.path).replace(LEADING_SLASH, '')}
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
