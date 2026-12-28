import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { AuthProvider, useAuth } from '@/context/AuthContext'
import { fetchMe, logout as postLogout, register as postRegister } from '@/api/auth'
import type { UserInfo } from '@/api/types/user'

vi.mock('@/api/auth', () => ({
  fetchMe: vi.fn(),
  login: vi.fn(),
  register: vi.fn(),
  logout: vi.fn(),
}))

const mockedFetchMe = vi.mocked(fetchMe)
const mockedLogout = vi.mocked(postLogout)
const mockedRegister = vi.mocked(postRegister)

const USER: UserInfo = {
  id: 1,
  username: 'dayixia_001',
  email: 'dayixia@example.com',
  nickname: '小搭',
  avatar: '',
  role: 'user',
}

function Probe() {
  const { user, status, logout, register } = useAuth()
  return (
    <div>
      <span data-testid="status">{status}</span>
      <span data-testid="user">{user?.username ?? ''}</span>
      <button type="button" onClick={() => void logout()}>
        退出
      </button>
      <button type="button" onClick={() => void register('new_user', 'new@example.com', 'abc12345')}>
        注册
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
    mockedRegister.mockReset()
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

  it('注册成功不写入登录态缓存也不切换为已登录', async () => {
    mockedFetchMe.mockRejectedValue(new Error('not logged in'))
    mockedRegister.mockResolvedValue(null)
    const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } })

    renderWithClient(queryClient)
    await waitFor(() => expect(screen.getByTestId('status')).toHaveTextContent('anonymous'))

    fireEvent.click(screen.getByRole('button', { name: '注册' }))

    await waitFor(() =>
      expect(mockedRegister).toHaveBeenCalledWith('new_user', 'new@example.com', 'abc12345'),
    )
    expect(screen.getByTestId('status')).toHaveTextContent('anonymous')
    expect(screen.getByTestId('user')).toHaveTextContent('')
    expect(queryClient.getQueryData(['auth', 'me'])).toBeUndefined()
  })
})
