import { lazy, Suspense, type ReactNode } from 'react'

// 代码高亮器体积较大，仅在展示独立代码文件时按需加载
const LazyCodeBlockRenderer = lazy(() =>
  import('@ant-design/agentic-ui/dist/MarkdownRenderer/renderers/CodeRenderer.js').then(
    (module) => ({ default: module.CodeBlockRenderer }),
  ),
)

interface CodeContentProps {
  content: string
  language?: string
  fallback?: ReactNode
}

/** 独立代码文件预览：复用 agentic-ui 的代码块渲染器并保持懒加载 */
export default function CodeContent({ content, language, fallback }: CodeContentProps) {
  return (
    <Suspense fallback={fallback ?? <pre>{content}</pre>}>
      <LazyCodeBlockRenderer language={language}>{content}</LazyCodeBlockRenderer>
    </Suspense>
  )
}
