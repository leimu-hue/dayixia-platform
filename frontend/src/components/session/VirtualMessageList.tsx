import { useEffect, useRef, useState, type ReactNode } from 'react'
import { cn } from '@/components/common/shared/cn'

const DEFAULT_ESTIMATE_HEIGHT = 96
const DEFAULT_OVERSCAN = 600

interface VirtualMessageListProps<T> {
  items: T[]
  getKey: (item: T) => string | number
  renderItem: (item: T) => ReactNode
  /** 列表顶部内容：加载更早消息按钮、错误提示等 */
  header?: ReactNode
  /** 列表底部内容：生成中提示等 */
  footer?: ReactNode
  /** 无消息时的空态 */
  empty?: ReactNode
  estimateItemHeight?: number
  overscan?: number
  className?: string
}

interface MeasuredRowProps {
  itemKey: string
  onMeasure: (key: string, height: number) => void
  children: ReactNode
}

/** 单个可见消息行：ResizeObserver 动态测量高度回传给虚拟列表 */
function MeasuredRow({ itemKey, onMeasure, children }: MeasuredRowProps) {
  const nodeRef = useRef<HTMLDivElement>(null)
  const onMeasureRef = useRef(onMeasure)

  useEffect(() => {
    onMeasureRef.current = onMeasure
  }, [onMeasure])

  useEffect(() => {
    const node = nodeRef.current
    if (!node) return
    const report = () => {
      const height = node.getBoundingClientRect().height
      if (height > 0) onMeasureRef.current(itemKey, height)
    }
    report()
    if (typeof ResizeObserver === 'undefined') return
    const observer = new ResizeObserver(report)
    observer.observe(node)
    return () => observer.disconnect()
  }, [itemKey])

  return (
    <div ref={nodeRef} className="box-border w-full min-w-0 flex-none py-2">
      {children}
    </div>
  )
}

/**
 * 消息级虚拟列表：只挂载视口附近消息，离屏消息用等高占位代替，
 * 支持动态消息高度、加载更早消息与贴底自动滚动。
 */
export default function VirtualMessageList<T>({
  items,
  getKey,
  renderItem,
  header,
  footer,
  empty,
  estimateItemHeight = DEFAULT_ESTIMATE_HEIGHT,
  overscan = DEFAULT_OVERSCAN,
  className,
}: VirtualMessageListProps<T>) {
  const viewportRef = useRef<HTMLDivElement>(null)
  const pinnedRef = useRef(true)
  const [heights, setHeights] = useState<Record<string, number>>({})
  const [scrollTop, setScrollTop] = useState(0)
  const [viewportHeight, setViewportHeight] = useState(() =>
    typeof window === 'undefined' ? 600 : window.innerHeight,
  )

  useEffect(() => {
    const node = viewportRef.current
    if (!node || typeof ResizeObserver === 'undefined') return
    const observer = new ResizeObserver((entries) => {
      const entry = entries[0]
      if (entry && entry.contentRect.height > 0) setViewportHeight(entry.contentRect.height)
    })
    observer.observe(node)
    return () => observer.disconnect()
  }, [])

  const keys = items.map((item) => String(getKey(item)))
  const heightAt = (index: number) => heights[keys[index] ?? ''] ?? estimateItemHeight

  const offsets = new Array<number>(items.length)
  let totalHeight = 0
  for (let index = 0; index < items.length; index += 1) {
    offsets[index] = totalHeight
    totalHeight += heightAt(index)
  }

  let startIndex = 0
  while (
    startIndex < items.length &&
    (offsets[startIndex] ?? 0) + heightAt(startIndex) < scrollTop - overscan
  ) {
    startIndex += 1
  }
  if (items.length > 0) {
    startIndex = Math.min(startIndex, items.length - 1)
  }

  const visibleBottom = scrollTop + viewportHeight + overscan
  let endIndex = items.length
  for (let index = startIndex; index < items.length; index += 1) {
    if ((offsets[index] ?? 0) > visibleBottom) {
      endIndex = index
      break
    }
  }
  if (items.length > 0) {
    endIndex = Math.max(endIndex, startIndex + 1)
  }

  const topSpacerHeight = items.length > 0 ? (offsets[startIndex] ?? 0) : 0
  const bottomSpacerHeight =
    endIndex < items.length ? totalHeight - (offsets[endIndex] ?? totalHeight) : 0
  const visibleItems = items.slice(startIndex, endIndex)
  const lastKey = items.length > 0 ? (keys[keys.length - 1] ?? '') : ''

  // 新消息追加、测量高度变化时，如果用户仍在底部就继续贴底
  useEffect(() => {
    const node = viewportRef.current
    if (!node || !pinnedRef.current) return
    node.scrollTop = node.scrollHeight
  }, [items.length, lastKey, heights])

  const handleScroll = () => {
    const node = viewportRef.current
    if (!node) return
    setScrollTop(node.scrollTop)
    pinnedRef.current = node.scrollHeight - (node.scrollTop + node.clientHeight) <= 80
  }

  const handleMeasure = (key: string, height: number) => {
    setHeights((previous) => {
      const cached = previous[key]
      if (cached !== undefined && Math.abs(cached - height) < 0.5) return previous
      return { ...previous, [key]: height }
    })
  }

  return (
    <div
      ref={viewportRef}
      className={cn(
        'h-full w-full min-w-0 min-h-0 flex-1 overflow-x-hidden overflow-y-auto overscroll-contain',
        className,
      )}
      data-testid="virtual-message-list"
      onScroll={handleScroll}
    >
      <div className="mx-auto box-border flex w-full max-w-205 flex-col px-3 pt-1 pb-6 sm:px-6">
        {header}
        {items.length === 0 && empty ? (
          empty
        ) : (
          <>
            {topSpacerHeight > 0 ? (
              <div style={{ height: topSpacerHeight }} aria-hidden="true" />
            ) : null}
            {visibleItems.map((item, visibleIndex) => {
              const absoluteIndex = startIndex + visibleIndex
              const key = keys[absoluteIndex] ?? String(absoluteIndex)
              return (
                <MeasuredRow key={key} itemKey={key} onMeasure={handleMeasure}>
                  {renderItem(item)}
                </MeasuredRow>
              )
            })}
            {bottomSpacerHeight > 0 ? (
              <div style={{ height: bottomSpacerHeight }} aria-hidden="true" />
            ) : null}
          </>
        )}
        {footer}
      </div>
    </div>
  )
}
