import { render, screen } from '@testing-library/react'
import { MemoryRouter, Route, Routes, useLocation } from 'react-router'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { RequireAdmin } from '@/router'
import { useAuth } from '@/context/AuthContext'

vi.mock('@/context/AuthContext', () => ({
  useAuth: vi.fn(),
}))

const mockedUseAuth = vi.mocked(useAuth)

/** 把当前地址渲染出来，避免只断言页面文案而漏掉 redirect 参数 */
function LocationProbe() {
  const location = useLocation()
  return (
    <div data-testid="location">
      {location.pathname}
      {location.search}
    </div>
  )
}

function renderGuarded() {
  return render(
    <MemoryRouter initialEntries={['/admin/users?status=1']}>
      <Routes>
        <Route
          path="/admin/users"
          element={
            <RequireAdmin>
              <div>管理页内容</div>
            </RequireAdmin>
          }
        />
        <Route path="/login" element={<LocationProbe />} />
        <Route path="/" element={<LocationProbe />} />
      </Routes>
    </MemoryRouter>,
  )
}

describe('RequireAdmin', () => {
  beforeEach(() => {
    mockedUseAuth.mockReset()
  })

  it('未登录访问管理页时跳登录页并带上原始路径与查询串', () => {
    mockedUseAuth.mockReturnValue({
      status: 'anonymous',
      user: null,
    } as ReturnType<typeof useAuth>)

    renderGuarded()

    expect(screen.getByTestId('location')).toHaveTextContent(
      '/login?redirect=%2Fadmin%2Fusers%3Fstatus%3D1',
    )
  })

  it('已登录管理员可以进入管理页', () => {
    mockedUseAuth.mockReturnValue({
      status: 'authenticated',
      user: { id: 1, role: 'admin' },
    } as ReturnType<typeof useAuth>)

    renderGuarded()

    expect(screen.getByText('管理页内容')).toBeInTheDocument()
  })
})
