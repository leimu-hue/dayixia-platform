import { Alert, Button } from 'antd'
import type { CSSProperties } from 'react'
import { apiErrorMessage } from '@/api/errors'

interface ErrorAlertProps {
  title: string
  error: unknown
  /** 传入时展示「重试」按钮，点击后调用 */
  onRetry?: (() => void) | undefined
  className?: string | undefined
  style?: CSSProperties | undefined
}

/** 请求失败提示：统一展示接口错误文案，并可按需提供重试入口 */
export default function ErrorAlert({ title, error, onRetry, className, style }: ErrorAlertProps) {
  return (
    <Alert
      type="error"
      showIcon
      {...(className ? { className } : {})}
      {...(style ? { style } : {})}
      title={title}
      description={apiErrorMessage(error)}
      {...(onRetry
        ? {
            action: (
              <Button size="small" onClick={onRetry}>
                重试
              </Button>
            ),
          }
        : {})}
    />
  )
}
