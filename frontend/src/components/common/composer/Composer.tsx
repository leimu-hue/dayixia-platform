import { ArrowUpOutlined } from '@ant-design/icons'
import { Button } from 'antd'
import {
  useEffect,
  useRef,
  useState,
  type KeyboardEvent as ReactKeyboardEvent,
  type ReactNode,
} from 'react'
import { cn } from '@/components/common/shared/cn'

const BOX_CLASS =
  'flex w-full flex-col gap-2 rounded-2xl border border-border-secondary bg-container px-3 pt-2.5 pb-2 transition-[border-color,box-shadow] duration-200 ease-out focus-within:border-primary-border focus-within:ring-3 focus-within:ring-primary-bg motion-reduce:transition-none'
const TEXTAREA_CLASS =
  'm-0 max-h-45 min-h-6 w-full resize-none overflow-y-hidden bg-transparent px-0.5 pt-0.5 text-sm leading-relaxed text-fg outline-none placeholder:text-fg-placeholder disabled:cursor-not-allowed disabled:text-fg-disabled'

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
  disableWhenEmpty?: boolean
  submitSize?: 'small' | 'middle' | 'large'
  textareaClassName?: string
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
  disableWhenEmpty = false,
  submitSize = 'small',
  textareaClassName,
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
    <div className={cn(BOX_CLASS, disabled && 'bg-fill-quaternary', className)}>
      <textarea
        ref={textareaRef}
        className={cn(TEXTAREA_CLASS, textareaClassName)}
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
      <div className="flex min-w-0 items-center gap-2">
        <div className="flex min-w-0 flex-1 items-center gap-2 overflow-x-auto">{footer}</div>
        <Button
          className="flex-none"
          type="primary"
          shape="circle"
          size={submitSize}
          icon={<ArrowUpOutlined aria-hidden />}
          loading={pending}
          disabled={disabled || (disableWhenEmpty ? value.trim().length === 0 : false)}
          aria-label={submitLabel}
          onClick={() => void submit()}
        />
      </div>
    </div>
  )
}
