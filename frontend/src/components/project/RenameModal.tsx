import { App, Button, Input, Modal } from 'antd'
import { useState } from 'react'
import styles from '@/components/project/RenameModal.module.css'

interface RenameModalProps {
  title: string
  label: string
  initialValue: string
  maxLength: number
  loading: boolean
  onCancel: () => void
  onSubmit: (value: string) => void
}

/** 重命名项目 / 会话的通用轻量弹窗：只收一个必填名称 */
export default function RenameModal({
  title,
  label,
  initialValue,
  maxLength,
  loading,
  onCancel,
  onSubmit,
}: RenameModalProps) {
  const { field, label: labelClass } = styles
  const { message } = App.useApp()
  const [value, setValue] = useState(initialValue)

  const submit = () => {
    if (loading) return
    const trimmed = value.trim()
    if (!trimmed) {
      message.error('不能为空')
      return
    }
    onSubmit(trimmed)
  }

  const handleCancel = () => {
    if (!loading) onCancel()
  }

  return (
    <Modal
      open
      title={title}
      destroyOnHidden
      mask={{ closable: false }}
      onCancel={handleCancel}
      footer={[
        <Button key="cancel" disabled={loading} onClick={handleCancel}>
          取消
        </Button>,
        <Button key="save" type="primary" loading={loading} onClick={submit}>
          保存
        </Button>,
      ]}
    >
      <div className={field}>
        <label className={labelClass} htmlFor="rename-modal-input">
          {label}
        </label>
        <Input
          id="rename-modal-input"
          value={value}
          maxLength={maxLength}
          autoFocus
          disabled={loading}
          onFocus={(event) => event.target.select()}
          onChange={(event) => setValue(event.target.value)}
          onPressEnter={submit}
        />
      </div>
    </Modal>
  )
}
