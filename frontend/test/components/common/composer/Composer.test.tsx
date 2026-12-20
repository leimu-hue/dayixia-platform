import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { useState } from 'react'
import { describe, expect, it, vi } from 'vitest'
import Composer from '@/components/common/composer/Composer'

function ComposerHarness({
  onSubmit,
  disabled = false,
}: {
  onSubmit: (value: string) => void | Promise<void>
  disabled?: boolean
}) {
  const [value, setValue] = useState('')
  return (
    <Composer
      value={value}
      onChange={setValue}
      onSubmit={onSubmit}
      disabled={disabled}
      inputLabel="测试输入"
      submitLabel="发送"
      footer={<span>底栏内容</span>}
    />
  )
}

describe('Composer', () => {
  it('Enter 发送、Shift+Enter 不发送且保留换行', async () => {
    const onSubmit = vi.fn()
    render(<ComposerHarness onSubmit={onSubmit} />)
    const input = screen.getByLabelText('测试输入')

    fireEvent.change(input, { target: { value: '你好' } })
    fireEvent.keyDown(input, { key: 'Enter', shiftKey: true })
    expect(onSubmit).not.toHaveBeenCalled()

    fireEvent.keyDown(input, { key: 'Enter' })
    await waitFor(() => expect(onSubmit).toHaveBeenCalledWith('你好'))
    expect(screen.getByText('底栏内容')).toBeInTheDocument()
  })

  it('中文输入法组合态按 Enter 不触发发送', async () => {
    const onSubmit = vi.fn()
    render(<ComposerHarness onSubmit={onSubmit} />)
    const input = screen.getByLabelText('测试输入')

    fireEvent.change(input, { target: { value: 'nihao' } })
    fireEvent.compositionStart(input)
    fireEvent.keyDown(input, { key: 'Enter' })
    expect(onSubmit).not.toHaveBeenCalled()

    fireEvent.compositionEnd(input)
    fireEvent.keyDown(input, { key: 'Enter' })
    await waitFor(() => expect(onSubmit).toHaveBeenCalledTimes(1))
  })

  it('点击发送按钮提交，禁用态不可输入也不可点击', async () => {
    const onSubmit = vi.fn()
    const { rerender } = render(<ComposerHarness onSubmit={onSubmit} />)
    const input = screen.getByLabelText('测试输入')
    fireEvent.change(input, { target: { value: '内容' } })
    fireEvent.click(screen.getByRole('button', { name: '发送' }))
    await waitFor(() => expect(onSubmit).toHaveBeenCalledWith('内容'))

    rerender(<ComposerHarness onSubmit={onSubmit} disabled />)
    expect(screen.getByLabelText('测试输入')).toBeDisabled()
    expect(screen.getByRole('button', { name: '发送' })).toBeDisabled()
  })
})
