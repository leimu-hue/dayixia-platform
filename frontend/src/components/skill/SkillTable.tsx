import { Button, Empty, Flex, Space, Switch, Table, Tag, Tooltip, Typography, type TableProps } from 'antd'
import { EnabledStatus } from '@/api/types/common'
import type { Skill } from '@/api/types/skill'
import { MONO_FONT_FAMILY, SOURCE_TYPE_LABELS } from '@/components/skill/constants'
import { formatSkillSize, isRemoteSkill, shortenSourceUrl } from '@/components/skill/format'

const EMPTY_SKILLS = (
  <Empty
    image={Empty.PRESENTED_IMAGE_SIMPLE}
    description="没有符合条件的技能。调整筛选，或点击右上角「导入技能」开始。"
  />
)
const showTotal = (total: number) => `共 ${total} 条`

interface SkillTableProps {
  skills: Skill[]
  total: number
  page: number
  size: number
  loading: boolean
  /** 正在切换状态的行 ID：只让该行的开关转圈 */
  statusPendingId: number | null
  onPageChange: (page: number, size: number) => void
  onToggle: (skill: Skill) => void
  onDetail: (skill: Skill) => void
  onEdit: (skill: Skill) => void
  onResync: (skill: Skill) => void
  onDelete: (skill: Skill) => void
}

/** 技能清单：名称与描述、来源、资源统计、启停开关与行内操作 */
export default function SkillTable({
  skills,
  total,
  page,
  size,
  loading,
  statusPendingId,
  onPageChange,
  onToggle,
  onDetail,
  onEdit,
  onResync,
  onDelete,
}: SkillTableProps) {
  // 名称与描述不限宽，由固定布局把剩余空间给它；其余列定宽，避免内容把它们挤成竖排文字
  const columns: TableProps<Skill>['columns'] = [
    {
      title: '技能',
      key: 'skill',
      render: (_, record) => (
        <div style={{ minWidth: 0 }}>
          <div style={{ fontSize: 13.5, fontWeight: 600 }}>{record.name}</div>
          <Tooltip title={record.description}>
            <div
              style={{
                color: 'var(--ant-color-text-secondary)',
                fontSize: 12.5,
                overflow: 'hidden',
                textOverflow: 'ellipsis',
                whiteSpace: 'nowrap',
              }}
            >
              {record.description || '—'}
            </div>
          </Tooltip>
          <Typography.Text
            type="secondary"
            style={{ fontFamily: MONO_FONT_FAMILY, fontSize: 11.5 }}
          >
            #{record.id} · rev {record.revision}
          </Typography.Text>
        </div>
      ),
    },
    {
      title: '来源',
      key: 'source',
      width: 180,
      render: (_, record) => (
        <div style={{ minWidth: 0 }}>
          <Tag color={isRemoteSkill(record.sourceType) ? 'processing' : 'default'}>
            {SOURCE_TYPE_LABELS[record.sourceType]}
          </Tag>
          {/* 本地上传没有来源地址：只留类型标签，不占一行空占位 */}
          {record.sourceUrl ? (
            <Tooltip title={record.sourceUrl}>
              <div
                style={{
                  color: 'var(--ant-color-text-secondary)',
                  fontFamily: MONO_FONT_FAMILY,
                  fontSize: 12,
                  overflow: 'hidden',
                  textOverflow: 'ellipsis',
                  whiteSpace: 'nowrap',
                }}
              >
                {shortenSourceUrl(record.sourceUrl)}
              </div>
            </Tooltip>
          ) : null}
        </div>
      ),
    },
    {
      title: '资源',
      key: 'resource',
      width: 125,
      render: (_, record) => (
        <span style={{ fontFamily: MONO_FONT_FAMILY, fontSize: 12, whiteSpace: 'nowrap' }}>
          {record.fileCount} 个 · {formatSkillSize(record.totalSize)}
        </span>
      ),
    },
    {
      title: '状态',
      key: 'status',
      width: 110,
      render: (_, record) => (
        <Flex align="center" gap={6}>
          <Switch
            size="small"
            checked={record.status === EnabledStatus.Enabled}
            loading={statusPendingId === record.id}
            onChange={() => onToggle(record)}
            aria-label={`切换技能「${record.name}」状态`}
          />
          <span style={{ color: 'var(--ant-color-text-secondary)', fontSize: 12 }}>
            {record.status === EnabledStatus.Enabled ? '启用' : '停用'}
          </span>
        </Flex>
      ),
    },
    {
      title: '更新时间',
      key: 'updateTime',
      width: 175,
      render: (_, record) => (
        <span style={{ fontFamily: MONO_FONT_FAMILY, fontSize: 12, whiteSpace: 'nowrap' }}>
          {record.updateTime}
        </span>
      ),
    },
    {
      title: '操作',
      key: 'action',
      width: 195,
      render: (_, record) => (
        <Space size={0}>
          {isRemoteSkill(record.sourceType) ? (
            <Button type="link" size="small" onClick={() => onResync(record)}>
              同步
            </Button>
          ) : null}
          <Button type="link" size="small" onClick={() => onDetail(record)}>
            详情
          </Button>
          <Button type="link" size="small" onClick={() => onEdit(record)}>
            编辑
          </Button>
          <Button type="link" size="small" danger onClick={() => onDelete(record)}>
            删除
          </Button>
        </Space>
      ),
    },
  ]

  return (
    <Table<Skill>
      rowKey="id"
      columns={columns}
      dataSource={skills}
      loading={loading}
      locale={{ emptyText: EMPTY_SKILLS }}
      // 固定布局：列宽按 columns 的 width 生效，长描述只在自己的列里省略，不会把相邻列压成竖排
      tableLayout="fixed"
      scroll={{ x: 1020 }}
      pagination={{
        current: page,
        pageSize: size,
        total,
        showSizeChanger: true,
        showTotal,
        onChange: onPageChange,
      }}
    />
  )
}
