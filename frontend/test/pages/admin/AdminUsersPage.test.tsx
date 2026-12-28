import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { App as AntdApp } from 'antd'
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import { MemoryRouter, Route, Routes, useLocation } from 'react-router'
import { beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('@/api/admin', () => ({
  fetchUsers: vi.fn(),
  updateUserStatus: vi.fn(),
  approveUser: vi.fn(),
  rejectUser: vi.fn(),
}))

vi.mock('@/context/AuthContext', () => ({
  useAuth: vi.fn(),
}))

import { approveUser, fetchUsers, rejectUser, updateUserStatus } from '@/api/admin'
import type { AdminUserItem } from '@/api/types/admin'
import { useAuth } from '@/context/AuthContext'
import AdminUsersPage from '@/pages/admin/AdminUsersPage'

const mockedFetchUsers = vi.mocked(fetchUsers)
const mockedUpdateStatus = vi.mocked(updateUserStatus)
const mockedApprove = vi.mocked(approveUser)
const mockedReject = vi.mocked(rejectUser)
const mockedUseAuth = vi.mocked(useAuth)

function makeUser(overrides: Partial<AdminUserItem> = {}): AdminUserItem {
  return {
    id: 10,
    username: 'dayixia_001',
    email: 'dayixia_001@example.com',
    nickname: '小搭',
    avatar: '',
    role: 'user',
    status: 2,
    rejectReason: '',
    lastLoginTime: '2026-12-27 10:00:00',
    createTime: '2026-12-27 09:00:00',
    ...overrides,
  }
}

function LocationProbe() {
  const location = useLocation()
  return <div data-testid="location">{`${location.pathname}${location.search}`}</div>
}

function renderPage(initialEntry = '/admin/users') {
  const queryClient = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  })
  return render(
    <QueryClientProvider client={queryClient}>
      <AntdApp>
        <MemoryRouter initialEntries={[initialEntry]}>
          <LocationProbe />
          <Routes>
            <Route path="/admin/users" element={<AdminUsersPage />} />
          </Routes>
        </MemoryRouter>
      </AntdApp>
    </QueryClientProvider>,
  )
}

describe('AdminUsersPage', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    mockedUseAuth.mockReturnValue({
      user: {
        id: 1,
        username: 'admin01',
        email: 'admin01@example.com',
        nickname: '管理员',
        avatar: '',
        role: 'admin',
      },
      status: 'authenticated',
      login: vi.fn(),
      register: vi.fn(),
      logout: vi.fn(),
      applyUser: vi.fn(),
    } as ReturnType<typeof useAuth>)
    mockedFetchUsers.mockResolvedValue({
      total: 1,
      page: 1,
      size: 10,
      list: [makeUser()],
    })
    mockedApprove.mockResolvedValue(null)
    mockedReject.mockResolvedValue(null)
    mockedUpdateStatus.mockResolvedValue(null)
  })

  it('从 URL 还原用户 ID 与四态筛选并展示可移除标签', async () => {
    mockedFetchUsers.mockResolvedValue({
      total: 1,
      page: 1,
      size: 10,
      list: [makeUser({ id: 42, status: 3, rejectReason: '资料不完整' })],
    })
    renderPage('/admin/users?id=42&status=3')

    await waitFor(() =>
      expect(mockedFetchUsers).toHaveBeenCalledWith({
        page: 1,
        size: 10,
        id: 42,
        status: 3,
      }),
    )
    expect(await screen.findByText('用户 ID：42')).toBeInTheDocument()
    expect(screen.getByText('状态：已驳回')).toBeInTheDocument()
    expect(await screen.findByText('资料不完整')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: /通\s*过/ })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /驳\s*回/ })).toBeNull()

    const idTag = screen.getByText('用户 ID：42').closest('.ant-tag')
    expect(idTag).not.toBeNull()
    const closeIcon = idTag?.querySelector('.ant-tag-close-icon')
    expect(closeIcon).not.toBeNull()
    fireEvent.click(closeIcon as Element)

    await waitFor(() =>
      expect(screen.getByTestId('location')).not.toHaveTextContent('id=42'),
    )
    await waitFor(() =>
      expect(mockedFetchUsers).toHaveBeenLastCalledWith({
        page: 1,
        size: 10,
        status: 3,
      }),
    )
  })

  it('URL 中状态为空串或非法值时按全部处理，不误解析为禁用', async () => {
    renderPage('/admin/users?status=')

    await waitFor(() =>
      expect(mockedFetchUsers).toHaveBeenCalledWith({
        page: 1,
        size: 10,
      }),
    )
    expect(screen.queryByText('状态：禁用')).toBeNull()
  })

  it('待审核账号可通过或驳回，驳回原因校验后提交', async () => {
    renderPage()
    expect(await screen.findByText('dayixia_001')).toBeInTheDocument()
    expect(screen.getByText('待审核')).toBeInTheDocument()

    fireEvent.click(screen.getByRole('button', { name: /驳\s*回/ }))
    const dialog = await screen.findByRole('dialog')
    fireEvent.click(within(dialog).getByRole('button', { name: /确认驳回/ }))
    expect(await screen.findByText('请填写 1–200 字的驳回原因')).toBeInTheDocument()
    expect(mockedReject).not.toHaveBeenCalled()

    const textarea = within(dialog).getByLabelText('驳回原因')
    fireEvent.change(textarea, { target: { value: '  资料不完整  ' } })
    fireEvent.click(within(dialog).getByRole('button', { name: /确认驳回/ }))

    await waitFor(() => expect(mockedReject).toHaveBeenCalledWith(10, '资料不完整'))
  })

  it('审核通过调用通过接口', async () => {
    renderPage()
    await screen.findByText('dayixia_001')

    fireEvent.click(screen.getByRole('button', { name: /通\s*过/ }))
    const confirm = await screen.findByRole('button', { name: /确\s*认/ })
    fireEvent.click(confirm)

    await waitFor(() => expect(mockedApprove).toHaveBeenCalledWith(10))
  })

  it('正常与禁用账号只提供启用或禁用操作', async () => {
    mockedFetchUsers.mockResolvedValue({
      total: 2,
      page: 1,
      size: 10,
      list: [
        makeUser({ id: 11, username: 'normal_user', status: 1 }),
        makeUser({ id: 12, username: 'disabled_user', status: 0 }),
      ],
    })
    renderPage()

    expect(await screen.findByText('normal_user')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: /禁\s*用/ })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: /启\s*用/ })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /通\s*过/ })).toBeNull()
    expect(screen.queryByRole('button', { name: /驳\s*回/ })).toBeNull()

    fireEvent.click(screen.getByRole('button', { name: /禁\s*用/ }))
    fireEvent.click(await screen.findByRole('button', { name: /确\s*认/ }))
    await waitFor(() => expect(mockedUpdateStatus).toHaveBeenCalledWith(11, 0))
  })
})
