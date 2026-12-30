import { Button, Empty, Space, Table, Tag, Tooltip, Typography, type TableProps } from 'antd'
import type { Skill } from '@/api/types/skill'
import {
  ENABLED_STATUS_COLORS,
  ENABLED_STATUS_LABELS,
} from '@/components/common/shared/constants'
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
  onPageChange: (page: number, size: number) => void
  onDetail: (skill: Skill) => void
  onDelete: (skill: Skill) => void
}

/** 技能清单：突出当前发布版本与草稿状态，编辑操作进入详情和版本管理 */
export default function SkillTable({
  skills,
  total,
  page,
  size,
  loading,
  onPageChange,
  onDetail,
  onDelete,
}: SkillTableProps) {
  const columns: TableProps<Skill>['columns'] = [
    {
      title: '技能',
      key: 'skill',
      render: (_, record) => (
        <div style={{ minWidth: 0 }}>
          <Button type="link" size="small" onClick={() => onDetail(record)} style={{ padding: 0, fontWeight: 600 }}>
            {record.name}
          </Button>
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
      title: '当前版本',
      key: 'version',
      width: 130,
      render: (_, record) => (
        <div>
          <Typography.Text strong>
            {record.currentVersionId ? `v${record.revision}` : '未发布'}
          </Typography.Text>
          {record.editVersionId ? (
            <div>
              <Tag color="warning" style={{ marginInlineEnd: 0 }}>
                edit 编辑中
              </Tag>
            </div>
          ) : (
            <Typography.Text type="secondary" style={{ display: 'block', fontSize: 12 }}>
              无编辑版本
            </Typography.Text>
          )}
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
      width: 100,
      render: (_, record) => (
        <Tag color={ENABLED_STATUS_COLORS[record.status]}>
          {ENABLED_STATUS_LABELS[record.status]}
        </Tag>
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
      width: 120,
      render: (_, record) => (
        <Space size={0}>
          <Button type="link" size="small" onClick={() => onDetail(record)}>
            详情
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
      scroll={{ x: 1120 }}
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
