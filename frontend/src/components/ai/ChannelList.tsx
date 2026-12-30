import { Empty, Tag } from 'antd'
import { useEffect, useRef } from 'react'
import type { AiChannel } from '@/api/types/ai'
import {
  ENABLED_STATUS_COLORS,
  ENABLED_STATUS_LABELS,
} from '@/components/common/shared/constants'
import styles from '@/components/ai/ChannelList.module.css'

/** 静态空态 JSX 提到模块级，避免每次渲染重建（rendering-hoist-jsx） */
const EMPTY_CHANNELS = (
  <Empty
    image={Empty.PRESENTED_IMAGE_SIMPLE}
    description="还没有接入通道"
    style={{ padding: 16 }}
  />
)

interface ChannelListProps {
  channels: AiChannel[]
  /** 当前选中通道 ID；未显式选择时由页面回落到第一个通道 */
  selectedId: number | undefined
  onSelect: (id: number) => void
}

/** 左侧接入通道列表：整块可点、可聚焦，选中态由 aria-current 驱动视觉 */
export default function ChannelList({ channels, selectedId, onSelect }: ChannelListProps) {
  const {
    channelList,
    channelItem,
    channelItemActive,
    channelTop,
    channelName,
    channelMeta,
    channelKey,
  } = styles

  const activeRef = useRef<HTMLButtonElement | null>(null)

  // 程序化切换通道（如新增通道后自动选中）时，把选中项滚进列表可视区
  useEffect(() => {
    if (selectedId === undefined) return
    activeRef.current?.scrollIntoView({ block: 'nearest' })
  }, [selectedId])

  if (channels.length === 0) return EMPTY_CHANNELS

  return (
    <div className={channelList}>
      {channels.map((channel) => {
        const active = channel.id === selectedId
        return (
          <button
            key={channel.id}
            ref={active ? activeRef : undefined}
            type="button"
            aria-label={`选择通道：${channel.name}`}
            aria-current={active ? 'true' : undefined}
            className={active ? `${channelItem} ${channelItemActive}` : channelItem}
            onClick={() => onSelect(channel.id)}
          >
            <span className={channelTop}>
              <span className={channelName}>{channel.name}</span>
              <Tag color={ENABLED_STATUS_COLORS[channel.status]}>
                {ENABLED_STATUS_LABELS[channel.status]}
              </Tag>
            </span>
            <span className={channelMeta}>
              {channel.brand} · {channel.modelCount} 个模型
            </span>
            <span className={channelKey}>
              {channel.apiKeyConfigured ? channel.apiKeyMasked : '未配置密钥'}
            </span>
          </button>
        )
      })}
    </div>
  )
}
