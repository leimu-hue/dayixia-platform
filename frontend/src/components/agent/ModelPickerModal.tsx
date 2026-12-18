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
import { fetchModels } from '@/api/ai'
import { apiErrorMessage } from '@/api/client'
import { Modality } from '@/api/types/ai'
import type { AgentModelRef } from '@/api/types/agent'
import { EnabledStatus } from '@/api/types/common'

const PICKER_PAGE_SIZE = 10

interface ModelPickerModalProps {
  /** 打开时携带已选模型 */
  value: AgentModelRef[]
  onCancel: () => void
  onOk: (models: AgentModelRef[]) => void
}

/**
 * 模型选择弹窗：服务端分页 + 关键字搜索，已选跨页保留。
 *
 * <p>选项同时展示模型名与所属通道，避免不同提供商的同名模型选错；只列出启用且输出含文本的模型。
 * 父组件按需挂载本组件，用挂载时机重置内部状态，不写 effect 同步。
 */
export default function ModelPickerModal({ value, onCancel, onOk }: ModelPickerModalProps) {
  const [page, setPage] = useState(1)
  const [keyword, setKeyword] = useState('')
  const [search, setSearch] = useState('')
  const [selected, setSelected] = useState<Map<number, AgentModelRef>>(
    () => new Map(value.map((model) => [model.modelId, model])),
  )

  const modelsQuery = useQuery({
    queryKey: cacheKey.modelPicker(page, search),
    queryFn: () => {
      const params = {
        page,
        size: PICKER_PAGE_SIZE,
        status: EnabledStatus.Enabled,
      }
      return fetchModels(search ? { ...params, keyword: search } : params)
    },
    placeholderData: keepPreviousData,
  })

  const items = (modelsQuery.data?.list ?? []).filter((model) =>
    model.outputModalities.includes(Modality.Text),
  )
  const total = modelsQuery.data?.total ?? 0

  const toggle = (model: AgentModelRef, checked: boolean) => {
    setSelected((previous) => {
      const next = new Map(previous)
      if (checked) next.set(model.modelId, model)
      else next.delete(model.modelId)
      return next
    })
  }

  const selectCurrentPage = () => {
    setSelected((previous) => {
      const next = new Map(previous)
      items.forEach((model) =>
        next.set(model.id, {
          modelId: model.id,
          modelName: model.displayName,
          channelName: model.channelName,
        }),
      )
      return next
    })
  }

  return (
    <Modal
      open
      title="选择模型"
      width={680}
      okText="确定"
      cancelText="取消"
      okButtonProps={{ disabled: modelsQuery.isLoading }}
      onOk={() => onOk(Array.from(selected.values()))}
      onCancel={onCancel}
    >
      <Flex vertical gap={12}>
        <Input.Search
          allowClear
          placeholder="搜索模型标识或展示名"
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
        {modelsQuery.error ? (
          <Alert
            type="error"
            showIcon
            title="模型列表加载失败"
            description={apiErrorMessage(modelsQuery.error)}
            action={
              <Button size="small" onClick={() => void modelsQuery.refetch()}>
                重试
              </Button>
            }
          />
        ) : null}
        {modelsQuery.isLoading ? (
          <Skeleton active title={false} paragraph={{ rows: 4 }} />
        ) : items.length === 0 ? (
          modelsQuery.error ? null : (
            <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description="暂无可选模型" />
          )
        ) : (
          <Listy
            items={items}
            rowKey="id"
            itemRender={(model) => (
              <Checkbox
                style={{ width: '100%' }}
                checked={selected.has(model.id)}
                onChange={(event) =>
                  toggle(
                    {
                      modelId: model.id,
                      modelName: model.displayName,
                      channelName: model.channelName,
                    },
                    event.target.checked,
                  )
                }
              >
                <Flex align="center" justify="space-between" gap={16} style={{ width: '100%' }}>
                  <span>{model.displayName}</span>
                  <Typography.Text type="secondary" style={{ fontSize: 12 }}>
                    {model.channelName}
                  </Typography.Text>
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
