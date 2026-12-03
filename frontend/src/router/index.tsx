import { lazy, Suspense, useEffect, type ReactNode } from 'react'
import { message, Spin } from 'antd'
import { BrowserRouter, Navigate, Route, Routes, useLocation } from 'react-router'
import { useAuth } from '../context/AuthContext'

// 布局外壳懒加载：未登录的登录首屏不下载 ProLayout（bundle-dynamic-imports）
const App = lazy(() => import('../App'))
const LoginPage = lazy(() => import('../pages/auth/LoginPage'))
const HomePage = lazy(() => import('../pages/home/HomePage'))
const ProfilePage = lazy(() => import('../pages/user/ProfilePage'))
const AdminUsersPage = lazy(() => import('../pages/admin/AdminUsersPage'))

function PageLoading() {
  return (
    <div style={{ display: 'flex', minHeight: '60vh', alignItems: 'center', justifyContent: 'center' }}>
      <Spin size="large" />
    </div>
  )
}

/** 跳转并提示：用于无权限等需要带说明的重定向 */
function RedirectWithNotice({ to, notice }: { to: string; notice: string }) {
  useEffect(() => {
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

export default function AppRouter() {
  return (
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
          <Route
            path="/"
            element={
              <RequireAuth>
                <App />
              </RequireAuth>
            }
          >
            <Route index element={<HomePage />} />
            <Route path="profile" element={<ProfilePage />} />
            <Route
              path="admin/users"
              element={
                <RequireAdmin>
                  <AdminUsersPage />
                </RequireAdmin>
              }
            />
          </Route>
          <Route path="*" element={<Navigate to="/" replace />} />
        </Routes>
      </Suspense>
    </BrowserRouter>
  )
}
