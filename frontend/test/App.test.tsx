import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter, useLocation } from 'react-router'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import App from '@/App'
import { useAuth } from '@/context/AuthContext'
import { ThemeProvider } from '@/context/ThemeContext'

vi.mock('@/context/AuthContext', () => ({
  useAuth: vi.fn(),
}))

const mockedUseAuth = vi.mocked(useAuth)

function LocationProbe() {
  const location = useLocation()
  return <div data-testid="location">{location.pathname}</div>
}

function renderApp(initialEntry: string) {
  return render(
    <MemoryRouter initialEntries={[initialEntry]}>
      <ThemeProvider>
        <LocationProbe />
        <App />
      </ThemeProvider>
    </MemoryRouter>,
  )
}

describe('App 外壳菜单', () => {
  beforeEach(() => {
    vi.clearAllMocks()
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

  it('管理端按目录分组展示菜单，不混入我的项目，并可切到用户端', async () => {
    renderApp('/admin/users')

    expect(await screen.findByText('系统管理')).toBeInTheDocument()
    expect(screen.getByText('业务管理')).toBeInTheDocument()
    expect(screen.getByText('智能体平台')).toBeInTheDocument()
    expect(screen.getByText('用户管理')).toBeInTheDocument()
    expect(screen.queryByText('我的项目')).toBeNull()
    expect(screen.queryByText(/首\s*页/)).toBeNull()

    fireEvent.click(screen.getByRole('button', { name: /进入用户端/ }))

    await waitFor(() => expect(screen.getByTestId('location')).toHaveTextContent('/projects'))
    expect(await screen.findByText('我的项目')).toBeInTheDocument()
    expect(screen.getByText(/首\s*页/)).toBeInTheDocument()
    expect(screen.queryByText('系统管理')).toBeNull()
    expect(screen.getByRole('button', { name: /返回管理后台/ })).toBeInTheDocument()
  })
})
