import { XProvider } from '@ant-design/x'
import xZhCN from '@ant-design/x/locale/zh_CN'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { App as AntdApp, type ThemeConfig } from 'antd'
import antdZhCN from 'antd/locale/zh_CN'
import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { AuthProvider } from '@/context/AuthContext'
import AppRouter from '@/router'

// 页面切换走本地路由与查询缓存，关闭自动重试与窗口聚焦重取，错误由页面直接展示
const queryClient = new QueryClient({
  defaultOptions: {
    queries: { retry: false, refetchOnWindowFocus: false },
    mutations: { retry: false },
  },
})

// 主题统一在入口配置，业务页面不感知具体色值
const theme: ThemeConfig = {
  token: {
    // 品牌主色：侧栏选中态、链接、主按钮都跟随这一处
    colorPrimary: '#2E5BFF',
    colorLink: '#2E5BFF',
    colorBgLayout: '#F4F6FB',
    borderRadius: 8,
    fontFamily:
      "-apple-system, BlinkMacSystemFont, 'Segoe UI', 'PingFang SC', 'Hiragino Sans GB', 'Microsoft YaHei', sans-serif",
  },
  components: {
    // 侧边菜单：40px 行高 + 10px 圆角 + 浅蓝选中底，与工作台设计稿一致
    Menu: {
      itemHeight: 40,
      itemBorderRadius: 10,
      itemMarginInline: 8,
      itemSelectedBg: '#EDF1FF',
      itemHoverBg: 'rgba(27, 33, 53, 0.05)',
      activeBarBorderWidth: 0,
    },
  },
}

// XProvider 会把同一份 locale 传给 antd，两份中文文案合并后才不会回退成英文
const locale = { ...antdZhCN, ...xZhCN }

// antd v6 不附带全局 reset，清掉浏览器默认 body 外边距，避免整页白边
document.body.style.margin = '0'

const container = document.getElementById('root')
if (!container) {
  throw new Error('Root element #root not found')
}

createRoot(container).render(
  <StrictMode>
    <QueryClientProvider client={queryClient}>
      <XProvider locale={locale} theme={theme}>
        {/* message / notification / modal 要有 App 提供上下文，才能在业务组件里拿到带主题的实例 */}
        <AntdApp>
          <AuthProvider>
            <AppRouter />
          </AuthProvider>
        </AntdApp>
      </XProvider>
    </QueryClientProvider>
  </StrictMode>,
)
