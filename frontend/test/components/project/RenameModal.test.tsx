import { App as AntdApp } from 'antd'
import { fireEvent, render, screen } from '@testing-library/react'
import { describe, expect, it, vi } from 'vitest'
import RenameModal from '@/components/project/RenameModal'

function renderModal(overrides: Partial<Parameters<typeof RenameModal>[0]> = {}) {
  const onSubmit = vi.fn()
  const onCancel = vi.fn()
  render(
    <AntdApp>
      <RenameModal
        title="重命名项目"
        label="项目名称（1–64 字）"
        initialValue="旧名称"
        maxLength={64}
        loading={false}
        onCancel={onCancel}
        onSubmit={onSubmit}
        {...overrides}
      />
    </AntdApp>,
  )
  return { onSubmit, onCancel }
}

describe('RenameModal', () => {
  it('空值不提交并提示，合法名称去首尾空白后回传', async () => {
    const { onSubmit } = renderModal()
    const input = screen.getByLabelText('项目名称（1–64 字）')
    expect(input).toHaveValue('旧名称')

    fireEvent.change(input, { target: { value: '   ' } })
    fireEvent.click(screen.getByRole('button', { name: /保\s*存/ }))
    expect(await screen.findByText('不能为空')).toBeInTheDocument()
    expect(onSubmit).not.toHaveBeenCalled()

    fireEvent.change(input, { target: { value: '  新名称  ' } })
    fireEvent.click(screen.getByRole('button', { name: /保\s*存/ }))
    expect(onSubmit).toHaveBeenCalledWith('新名称')
  })

  it('加载中禁用保存与取消', () => {
    const { onSubmit, onCancel } = renderModal({ loading: true })

    const save = screen.getByRole('button', { name: /保\s*存/ })
    const cancel = screen.getByRole('button', { name: /取\s*消/ })
    expect(save).toHaveClass('ant-btn-loading')
    expect(cancel).toBeDisabled()

    fireEvent.click(save)
    fireEvent.click(cancel)
    expect(onCancel).not.toHaveBeenCalled()
    expect(onSubmit).not.toHaveBeenCalled()
  })
})
