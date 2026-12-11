import { App } from 'antd'
import { useLocation, useNavigate } from 'react-router'
import { useAuth } from '@/context/AuthContext'

/**
 * 受限操作的统一守卫：已登录直接执行，未登录先提示再跳登录页（登录后回到当前页）。
 * 新增需要登录的操作（生成、保存、发布等）复用它，页面里不再各写一套登录判断。
 */
export function useAuthAction() {
  const { status } = useAuth()
  const navigate = useNavigate()
  const location = useLocation()
  const { message } = App.useApp()

  /** 包一层需要登录的操作；匿名用户会被带去登录页 */
  const runWithLogin = (action: () => void, hint = '登录后才能继续操作') => {
    if (status === 'authenticated') {
      action()
      return
    }
    if (status === 'loading') return
    message.info(hint)
    const redirect = `${location.pathname}${location.search}`
    navigate(`/login?redirect=${encodeURIComponent(redirect)}`)
  }

  return { runWithLogin }
}
