import { keepPreviousData, useQuery } from '@tanstack/react-query'
import {
  Alert,
  Button,
  Checkbox,
  Empty,
  Flex,
  Input,
  Listy,
  Modal,
  Pagination,
  Skeleton,
  Space,
  Tag,
  Typography,
} from 'antd'
import { useState } from 'react'
import { cacheKey } from '@/api/cache/cacheConstant'
import { apiErrorMessage } from '@/api/client'
import { fetchSkills } from '@/api/skill'
import type { AgentSkill } from '@/api/types/agent'
import { EnabledStatus } from '@/api/types/common'

const PICKER_PAGE_SIZE = 10

interface SkillPickerModalProps {
  /** 打开时携带已选技能；格式与详情接口一致 */
  value: AgentSkill[]
  onCancel: () => void
  onOk: (skills: AgentSkill[]) => void
}

/**
 * 技能选择弹窗：服务端分页 + 关键字搜索，已选跨页保留，「全选当前」只作用于当前页。
 *
 * <p>父组件按需挂载本组件，用挂载时机重置内部状态，不写 effect 同步。
 */
export default function SkillPickerModal({ value, onCancel, onOk }: SkillPickerModalProps) {
  const [page, setPage] = useState(1)
  const [keyword, setKeyword] = useState('')
  const [search, setSearch] = useState('')
  const [selected, setSelected] = useState<Map<number, string>>(
    () => new Map(value.map((skill) => [skill.id, skill.name])),
  )

  const skillsQuery = useQuery({
    queryKey: cacheKey.skillPicker(page, search),
    queryFn: () => {
      const params = {
        page,
        size: PICKER_PAGE_SIZE,
        status: EnabledStatus.Enabled,
      }
      return fetchSkills(search ? { ...params, keyword: search } : params)
    },
    placeholderData: keepPreviousData,
  })

  const items = skillsQuery.data?.list ?? []
  const total = skillsQuery.data?.total ?? 0

  const toggle = (id: number, name: string, checked: boolean) => {
    setSelected((previous) => {
      const next = new Map(previous)
      if (checked) next.set(id, name)
      else next.delete(id)
      return next
    })
  }

  const selectCurrentPage = () => {
    setSelected((previous) => {
      const next = new Map(previous)
      items.forEach((skill) => next.set(skill.id, skill.name))
      return next
    })
  }

  return (
    <Modal
      open
      title="选择技能"
      width={640}
      okText="确定"
      cancelText="取消"
      okButtonProps={{ disabled: skillsQuery.isLoading }}
      onOk={() => onOk(Array.from(selected, ([id, name]) => ({ id, name })))}
      onCancel={onCancel}
    >
      <Flex vertical gap={12}>
        <Input.Search
          allowClear
          placeholder="搜索技能名称或说明"
          value={keyword}
          onChange={(event) => setKeyword(event.target.value)}
          onSearch={(value) => {
            setSearch(value.trim())
            setPage(1)
          }}
        />
        <Space wrap>
          <Button size="small" onClick={selectCurrentPage} disabled={items.length === 0}>
            全选当前
          </Button>
          <Button size="small" onClick={() => setSelected(new Map())} disabled={selected.size === 0}>
            清空已选
          </Button>
          <Tag color="blue">已选 {selected.size} 个</Tag>
        </Space>
        {skillsQuery.error ? (
          <Alert
            type="error"
            showIcon
            title="技能列表加载失败"
            description={apiErrorMessage(skillsQuery.error)}
            action={
              <Button size="small" onClick={() => void skillsQuery.refetch()}>
                重试
              </Button>
            }
          />
        ) : null}
        {skillsQuery.isLoading ? (
          <Skeleton active title={false} paragraph={{ rows: 4 }} />
        ) : items.length === 0 ? (
          skillsQuery.error ? null : (
            <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description="暂无可选技能" />
          )
        ) : (
          <Listy
            items={items}
            rowKey="id"
            itemRender={(skill) => (
              <Checkbox
                checked={selected.has(skill.id)}
                onChange={(event) => toggle(skill.id, skill.name, event.target.checked)}
              >
                <Flex vertical>
                  <Typography.Text strong>{skill.name}</Typography.Text>
                  {skill.description ? (
                    <Typography.Text type="secondary" style={{ fontSize: 12 }}>
                      {skill.description}
                    </Typography.Text>
                  ) : null}
                </Flex>
              </Checkbox>
            )}
          />
        )}
        <Pagination
          size="small"
          current={page}
          pageSize={PICKER_PAGE_SIZE}
          total={total}
          showSizeChanger={false}
          onChange={setPage}
          style={{ alignSelf: 'flex-end' }}
        />
      </Flex>
    </Modal>
  )
}
