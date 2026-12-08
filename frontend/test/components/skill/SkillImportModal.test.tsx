import { fireEvent, render, screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'

import SkillImportModal from '@/components/skill/SkillImportModal'

const noop = () => undefined

function renderModal() {
  return render(<SkillImportModal onClose={noop} onImported={noop} onOpenDetail={noop} />)
}

describe('SkillImportModal', () => {
  it('默认展示上传技能包与覆盖开关', () => {
    renderModal()

    expect(screen.getByText('上传技能包')).toBeInTheDocument()
    expect(
      screen.getByText('拖拽 ZIP / Markdown 到这里，或点击选择文件'),
    ).toBeInTheDocument()
    expect(screen.getByText('开启后替换指令正文、资源与来源，保留启停状态与排序值')).toBeInTheDocument()
  })

  it('切到远程地址展示 URL、分支与子路径输入', () => {
    renderModal()

    fireEvent.click(screen.getByText('远程地址'))

    expect(
      screen.getByPlaceholderText('https://github.com/owner/repo/tree/main/skills/foo'),
    ).toBeInTheDocument()
    expect(screen.getByPlaceholderText('main')).toBeInTheDocument()
    expect(screen.getByPlaceholderText('skills/foo')).toBeInTheDocument()
  })

  it('未选择文件时提交给出本地提示，不发请求', async () => {
    renderModal()

    fireEvent.click(screen.getByRole('button', { name: '开始导入' }))

    expect(await screen.findByText('请先选择一个 .zip / .md / .markdown 文件')).toBeInTheDocument()
  })
})
