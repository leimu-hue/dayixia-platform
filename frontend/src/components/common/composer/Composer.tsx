import { ArrowUpOutlined } from '@ant-design/icons'
import { Button } from 'antd'
import {
  useEffect,
  useRef,
  useState,
  type KeyboardEvent as ReactKeyboardEvent,
  type ReactNode,
} from 'react'
import styles from '@/components/common/composer/Composer.module.css'

const { box, boxDisabled, textarea, toolbar, toolbarStart, submitButton } = styles

interface ComposerProps {
  value: string
  onChange: (value: string) => void
  onSubmit: (value: string) => void | Promise<void>
  placeholder?: string
  disabled?: boolean
  inputLabel?: string
  submitLabel?: string
  maxHeight?: number
  footer?: ReactNode
  className?: string
}

/**
 * 自研对话输入框：textarea 自适应高度，Enter 发送、Shift+Enter 换行，
 * 处理中文输入法组合态，不依赖富文本编辑器。
 */
export default function Composer({
  value,
  onChange,
  onSubmit,
  placeholder,
  disabled = false,
  inputLabel = '输入消息',
  submitLabel = '发送',
  maxHeight = 180,
  footer,
  className,
}: ComposerProps) {
  const textareaRef = useRef<HTMLTextAreaElement>(null)
  const composingRef = useRef(false)
  const [pending, setPending] = useState(false)

  useEffect(() => {
    const node = textareaRef.current
    if (!node) return
    node.style.height = 'auto'
    const nextHeight = Math.min(Math.max(node.scrollHeight, 24), maxHeight)
    node.style.height = `${nextHeight}px`
    node.style.overflowY = node.scrollHeight > maxHeight ? 'auto' : 'hidden'
  }, [value, maxHeight])

  const submit = async () => {
    if (disabled || pending) return
    setPending(true)
    try {
      await onSubmit(value)
    } finally {
      setPending(false)
    }
  }

  const handleKeyDown = (event: ReactKeyboardEvent<HTMLTextAreaElement>) => {
    if (event.key !== 'Enter' || event.shiftKey) return
    if (composingRef.current || event.nativeEvent.isComposing) return
    event.preventDefault()
    void submit()
  }

  return (
    <div
      className={`${box} ${disabled ? boxDisabled : ''} ${className ?? ''}`.trim()}
    >
      <textarea
        ref={textareaRef}
        className={textarea}
        aria-label={inputLabel}
        placeholder={placeholder}
        value={value}
        disabled={disabled}
        rows={1}
        onChange={(event) => onChange(event.target.value)}
        onCompositionStart={() => {
          composingRef.current = true
        }}
        onCompositionEnd={() => {
          composingRef.current = false
        }}
        onKeyDown={handleKeyDown}
      />
      <div className={toolbar}>
        <div className={toolbarStart}>{footer}</div>
        <Button
          className={submitButton ?? ''}
          type="primary"
          shape="circle"
          size="small"
          icon={<ArrowUpOutlined aria-hidden />}
          loading={pending}
          disabled={disabled}
          aria-label={submitLabel}
          onClick={() => void submit()}
        />
      </div>
    </div>
  )
}
