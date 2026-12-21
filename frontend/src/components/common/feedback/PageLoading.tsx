import { Spin } from 'antd'

/**
 * 路由与页面的统一加载态。
 * 外壳（ProLayout）与内容区各挂一个 Suspense 边界，都复用这里的占位。
 * 占位高度取 60vh，避免 chunk 下载期间布局塌陷。
 */
export default function PageLoading() {
  return (
    <div className="flex min-h-[60vh] items-center justify-center">
      <Spin size="large" />
    </div>
  )
}
