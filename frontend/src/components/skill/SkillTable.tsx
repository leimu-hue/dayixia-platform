import { Button, Empty, Flex, Space, Switch, Table, Tag, Tooltip, Typography, type TableProps } from 'antd'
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
  const columns: TableProps<Skill>['columns'] = [
    {
      title: '技能',
      key: 'skill',
      width: 320,
      render: (_, record) => (
        <div style={{ minWidth: 0 }}>
          <div style={{ fontSize: 13.5, fontWeight: 600 }}>{record.name}</div>
          <Tooltip title={record.description}>
            <div
              style={{
                color: 'rgba(0, 0, 0, 0.45)',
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
      width: 240,
      render: (_, record) => (
        <div style={{ minWidth: 0 }}>
          <Tag color={isRemoteSkill(record.sourceType) ? 'processing' : 'default'}>
            {SOURCE_TYPE_LABELS[record.sourceType]}
          </Tag>
          <Tooltip title={record.sourceUrl}>
            <div
              style={{
                color: 'rgba(0, 0, 0, 0.45)',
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
        </div>
      ),
    },
    {
      title: '资源',
      key: 'resource',
      width: 130,
      render: (_, record) => (
        <span style={{ fontFamily: MONO_FONT_FAMILY, fontSize: 12 }}>
          {record.fileCount} 个 · {formatSkillSize(record.totalSize)}
        </span>
      ),
    },
    {
      title: '状态',
      key: 'status',
      width: 120,
      render: (_, record) => (
        <Flex align="center" gap={6}>
          <Switch
            size="small"
            checked={record.status === 1}
            loading={statusPendingId === record.id}
            onChange={() => onToggle(record)}
            aria-label={`切换技能「${record.name}」状态`}
          />
          <span style={{ color: 'rgba(0, 0, 0, 0.45)', fontSize: 12 }}>
            {record.status === 1 ? '启用' : '停用'}
          </span>
        </Flex>
      ),
    },
    {
      title: '更新时间',
      key: 'updateTime',
      width: 170,
      render: (_, record) => (
        <span style={{ fontFamily: MONO_FONT_FAMILY, fontSize: 12 }}>{record.updateTime}</span>
      ),
    },
    {
      title: '操作',
      key: 'action',
      width: 220,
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
      scroll={{ x: 1200 }}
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
