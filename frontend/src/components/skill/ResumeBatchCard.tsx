import { ClockCircleOutlined, FolderOpenOutlined } from '@ant-design/icons'
import { Button, Flex, Tag, Typography } from 'antd'
import type { SkillBatchSummary } from '@/api/types/skill'
import { SkillBatchStatus, SkillSourceType } from '@/api/types/skill'
import {
  BATCH_STATUS_COLORS,
  BATCH_STATUS_LABELS,
  MONO_FONT_FAMILY,
} from '@/components/skill/constants'
import { shortenSourceUrl } from '@/components/skill/format'

/** 剩余有效期小于该阈值时提示即将过期 */
const EXPIRING_SOON_MS = 60 * 60 * 1000

interface ResumeBatchCardProps {
  batch: SkillBatchSummary
  /** 继续上次准备：拉取详情后进入勾选与提交 */
  onResume: () => void
  /** 放弃重来：先放弃旧批次再进入准备表单 */
  onRestart: () => void
  /** 放弃请求进行中 */
  restarting?: boolean
}

/**
 * 剩余有效期文案：已过期显示占位，小于 1 小时给出紧迫提示。
 *
 * <p>`expiresAt` 是服务端 ISO 8601 带偏移时间，直接解析即可；无值时按未知处理。
 */
function remainingText(expiresAt: string): string {
  if (!expiresAt) return '有效期未知'
  const deadline = new Date(expiresAt).getTime()
  if (!Number.isFinite(deadline)) return '有效期未知'
  const remaining = deadline - Date.now()
  if (remaining <= 0) return '已过期'
  const hours = Math.floor(remaining / (60 * 60 * 1000))
  const minutes = Math.floor((remaining % (60 * 60 * 1000)) / (60 * 1000))
  const text = hours > 0 ? `${hours} 小时 ${minutes} 分` : `${minutes} 分`
  return remaining < EXPIRING_SOON_MS ? `剩余 ${text}，即将过期` : `剩余有效期 ${text}`
}

/**
 * 来源文案：按 `sourceType` 选择展示字段，不在服务端拼接。
 *
 * <p>上传展示清洗后的原始文件名；GITHUB 展示地址 + 版本标识 + 仓库内子目录；
 * URL 直链只展示地址，`scanRoot` 不进卡片文案。
 */
function sourceLines(batch: SkillBatchSummary): { primary: string; secondary: string } {
  if (batch.sourceType === SkillSourceType.Upload) {
    return { primary: batch.sourceFileName || '本地上传包', secondary: '' }
  }
  const ref = batch.sourceRef ? `版本 ${batch.sourceRef}` : '默认分支'
  const root = batch.scanRoot ? `子目录 ${batch.scanRoot}` : ''
  if (batch.sourceType === SkillSourceType.Github) {
    return {
      primary: shortenSourceUrl(batch.sourceUrl),
      secondary: [ref, root].filter(Boolean).join(' · '),
    }
  }
  return { primary: shortenSourceUrl(batch.sourceUrl), secondary: '' }
}

/** 「继续上次准备」卡片：展示来源、候选数与剩余有效期，提供继续与放弃重来 */
export default function ResumeBatchCard({
  batch,
  onResume,
  onRestart,
  restarting = false,
}: ResumeBatchCardProps) {
  const source = sourceLines(batch)
  // 准备中的批次还没有候选，继续进去只是一张空清单；它占着唯一活跃槽位，放弃是唯一出口
  const preparing = batch.status === SkillBatchStatus.Preparing

  return (
    <Flex vertical gap={12}>
      <Typography.Text type="secondary" style={{ fontSize: 13 }}>
        {preparing
          ? '上一次准备还没有结束（可能仍在扫描，也可能已经中断）。它没有可勾选的候选，放弃后即可重新准备。'
          : '你有一个未完成的准备结果。继续可沿用它已扫描出的候选技能，放弃会删除暂存内容后重新准备。'}
      </Typography.Text>

      <Flex vertical gap={8} style={{ background: 'rgba(0, 0, 0, 0.02)', borderRadius: 8, padding: 12 }}>
        <Flex align="center" justify="space-between" gap={12}>
          <Flex align="center" gap={8} style={{ minWidth: 0 }}>
            <FolderOpenOutlined style={{ color: 'rgba(0, 0, 0, 0.45)' }} />
            <span style={{ fontFamily: MONO_FONT_FAMILY, fontSize: 12.5 }}>{source.primary}</span>
          </Flex>
          <Tag color={BATCH_STATUS_COLORS[batch.status]}>{BATCH_STATUS_LABELS[batch.status]}</Tag>
        </Flex>

        {source.secondary ? (
          <Typography.Text type="secondary" style={{ fontSize: 12 }}>
            {source.secondary}
          </Typography.Text>
        ) : null}

        <Flex align="center" gap={16} wrap>
          <Typography.Text type="secondary" style={{ fontSize: 12 }}>
            {preparing ? '候选尚未生成' : `候选技能 ${batch.candidateTotal} 个`}
          </Typography.Text>
          <Typography.Text type="secondary" style={{ fontSize: 12 }}>
            <ClockCircleOutlined style={{ marginRight: 4 }} />
            {remainingText(batch.expiresAt)}
          </Typography.Text>
          <Typography.Text type="secondary" style={{ fontSize: 12 }}>
            最近操作 {batch.updateTime || '—'}
          </Typography.Text>
        </Flex>

        {batch.status === SkillBatchStatus.Partial ? (
          <Typography.Text type="warning" style={{ fontSize: 12 }}>
            上次提交存在失败项，继续后可只重试失败项。
          </Typography.Text>
        ) : null}
      </Flex>

      <Flex gap={8} justify="flex-end">
        <Button danger loading={restarting} onClick={onRestart}>
          放弃并重新准备
        </Button>
        {preparing ? null : (
          <Button type="primary" onClick={onResume}>
            继续上次准备
          </Button>
        )}
      </Flex>
    </Flex>
  )
}
