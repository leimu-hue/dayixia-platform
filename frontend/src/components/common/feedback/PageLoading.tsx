import { Spin } from 'antd'
import styles from '@/components/common/feedback/PageLoading.module.css'

/**
 * 路由与页面的统一加载态。
 * 外壳（ProLayout）与内容区各挂一个 Suspense 边界，都复用这里的占位。
 */
export default function PageLoading() {
  const { loading } = styles
  return (
    <div className={loading}>
      <Spin size="large" />
    </div>
  )
}
