import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { AuthProvider, useAuth } from '@/context/AuthContext'
import { fetchMe, logout as postLogout } from '@/api/auth'
import type { UserInfo } from '@/api/types/user'

vi.mock('@/api/auth', () => ({
  fetchMe: vi.fn(),
  login: vi.fn(),
  register: vi.fn(),
  logout: vi.fn(),
}))

const mockedFetchMe = vi.mocked(fetchMe)
const mockedLogout = vi.mocked(postLogout)

const USER: UserInfo = {
  id: 1,
  username: 'dayixia_001',
  email: 'dayixia@example.com',
  nickname: '小搭',
  avatar: '',
  role: 'user',
}

function Probe() {
  const { user, status, logout } = useAuth()
  return (
    <div>
      <span data-testid="status">{status}</span>
      <span data-testid="user">{user?.username ?? ''}</span>
      <button type="button" onClick={() => void logout()}>
        退出
      </button>
    </div>
  )
}

function renderWithClient(queryClient: QueryClient) {
  return render(
    <QueryClientProvider client={queryClient}>
      <AuthProvider>
        <Probe />
      </AuthProvider>
    </QueryClientProvider>,
  )
}

describe('AuthProvider', () => {
  beforeEach(() => {
    mockedFetchMe.mockReset()
    mockedLogout.mockReset()
  })

  it('启动时经查询缓存恢复登录态', async () => {
    mockedFetchMe.mockResolvedValue(USER)
    const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } })

    renderWithClient(queryClient)

    expect(screen.getByTestId('status')).toHaveTextContent('loading')
    await waitFor(() => expect(screen.getByTestId('status')).toHaveTextContent('authenticated'))
    expect(screen.getByTestId('user')).toHaveTextContent(USER.username)
  })

  it('登出清理业务查询缓存并清空认证状态', async () => {
    mockedFetchMe.mockResolvedValue(USER)
    mockedLogout.mockResolvedValue(null)
    const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } })
    queryClient.setQueryData(['ai', 'agents', 'list'], [{ id: 1 }])
    renderWithClient(queryClient)
    await waitFor(() => expect(screen.getByTestId('status')).toHaveTextContent('authenticated'))

    fireEvent.click(screen.getByRole('button', { name: '退出' }))

    await waitFor(() => expect(screen.getByTestId('status')).toHaveTextContent('anonymous'))
    expect(queryClient.getQueryData(['ai', 'agents', 'list'])).toBeUndefined()
    expect(queryClient.getQueryData(['auth', 'me'])).toBeNull()
  })
})
