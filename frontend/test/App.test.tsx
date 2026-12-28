import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { fireEvent, render, screen } from '@testing-library/react'
import { MemoryRouter, useLocation } from 'react-router'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import App from '@/App'
import { fetchUnreadMessageCount } from '@/api/message'
import { useAuth } from '@/context/AuthContext'
import { ThemeProvider } from '@/context/ThemeContext'

vi.mock('@/context/AuthContext', () => ({
  useAuth: vi.fn(),
}))

vi.mock('@/api/message', () => ({
  fetchUnreadMessageCount: vi.fn(),
  fetchMessages: vi.fn(),
  markMessageRead: vi.fn(),
  markAllMessagesRead: vi.fn(),
}))

const mockedUseAuth = vi.mocked(useAuth)
const mockedFetchUnread = vi.mocked(fetchUnreadMessageCount)

function LocationProbe() {
  const location = useLocation()
  return <div data-testid="location">{location.pathname}</div>
}

function renderApp(initialEntry: string) {
  const queryClient = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  })
  return render(
    <QueryClientProvider client={queryClient}>
      <MemoryRouter initialEntries={[initialEntry]}>
        <ThemeProvider>
          <LocationProbe />
          <App />
        </ThemeProvider>
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

describe('App 外壳菜单', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    mockedFetchUnread.mockResolvedValue(0)
    mockedUseAuth.mockReturnValue({
      user: {
        id: 1,
        username: 'dayixia_ops',
        email: 'ops@example.com',
        nickname: '运营',
        avatar: '',
        role: 'admin',
      },
      status: 'authenticated',
      login: vi.fn(),
      register: vi.fn(),
      logout: vi.fn(),
      applyUser: vi.fn(),
    } as ReturnType<typeof useAuth>)
  })

  it('管理端按目录分组展示菜单，不混入我的项目，且不出现场景切换入口', async () => {
    renderApp('/admin/users')

    expect(await screen.findByText('系统管理')).toBeInTheDocument()
    expect(screen.getByText('业务管理')).toBeInTheDocument()
    expect(screen.getByText('智能体平台')).toBeInTheDocument()
    expect(screen.getByText('用户管理')).toBeInTheDocument()
    expect(screen.queryByText('我的项目')).toBeNull()
    expect(screen.queryByText(/首\s*页/)).toBeNull()
    expect(screen.queryByText('管理后台')).toBeNull()
    expect(screen.queryByText('用户端')).toBeNull()
    expect(screen.queryByRole('button', { name: /进入用户端/ })).toBeNull()
    expect(screen.queryByRole('button', { name: /返回管理后台/ })).toBeNull()
  })

  it('用户端只展示工作台菜单，且不出现场景切换入口', async () => {
    renderApp('/projects')

    expect(await screen.findByText('我的项目')).toBeInTheDocument()
    expect(screen.getByText(/首\s*页/)).toBeInTheDocument()
    expect(screen.queryByText('系统管理')).toBeNull()
    expect(screen.queryByText('管理后台')).toBeNull()
    expect(screen.queryByText('用户端')).toBeNull()
    expect(screen.queryByRole('button', { name: /进入用户端/ })).toBeNull()
    expect(screen.queryByRole('button', { name: /返回管理后台/ })).toBeNull()
  })

  it('管理员在用户端可从账号菜单进入管理后台', async () => {
    renderApp('/projects')

    await screen.findByText('我的项目')
    fireEvent.click(screen.getByRole('button', { name: '账号菜单：运营' }))
    fireEvent.click(await screen.findByText('管理后台'))

    expect(await screen.findByTestId('location')).toHaveTextContent('/admin/users')
  })

  it('登录后头部展示消息铃铛与未读数角标', async () => {
    mockedFetchUnread.mockResolvedValue(3)
    renderApp('/projects')

    expect(await screen.findByRole('button', { name: '平台消息，3 条未读' })).toBeInTheDocument()
    expect(await screen.findByText('3')).toBeInTheDocument()
  })

  it('普通用户账号菜单不出现管理后台入口', async () => {
    mockedUseAuth.mockReturnValue({
      user: {
        id: 2,
        username: 'dayixia_user',
        email: 'user@example.com',
        nickname: '用户',
        avatar: '',
        role: 'user',
      },
      status: 'authenticated',
      login: vi.fn(),
      register: vi.fn(),
      logout: vi.fn(),
      applyUser: vi.fn(),
    } as ReturnType<typeof useAuth>)

    renderApp('/projects')

    await screen.findByText('我的项目')
    fireEvent.click(screen.getByRole('button', { name: '账号菜单：用户' }))

    expect(await screen.findByText('个人中心')).toBeInTheDocument()
    expect(screen.queryByText('管理后台')).toBeNull()
  })
})
