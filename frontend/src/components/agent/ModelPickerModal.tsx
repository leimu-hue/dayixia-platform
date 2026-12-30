import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { Checkbox, Flex, Typography } from 'antd'
import { useState } from 'react'
import { cacheKey } from '@/api/cache/cacheConstant'
import { fetchModels } from '@/api/ai'
import { Modality } from '@/api/types/ai'
import type { AgentModelRef } from '@/api/types/agent'
import { EnabledStatus } from '@/api/types/common'
import PickerModal from '@/components/agent/PickerModal'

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
      return fetchModels({
        ...params,
        outputModality: Modality.Text,
        ...(search ? { keyword: search } : {}),
      })
    },
    placeholderData: keepPreviousData,
  })

  const items = modelsQuery.data?.list ?? []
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
    <PickerModal
      title="选择模型"
      width={680}
      searchPlaceholder="搜索模型标识或展示名"
      emptyText="暂无可选模型"
      errorTitle="模型列表加载失败"
      keyword={keyword}
      onKeywordChange={setKeyword}
      onSearch={(value) => {
        setSearch(value)
        setPage(1)
      }}
      items={items}
      getKey={(model) => model.id}
      renderItem={(model) => (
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
      selectedCount={selected.size}
      loading={modelsQuery.isLoading}
      error={modelsQuery.error}
      onRetry={() => void modelsQuery.refetch()}
      onSelectAll={selectCurrentPage}
      onClear={() => setSelected(new Map())}
      page={page}
      pageSize={PICKER_PAGE_SIZE}
      total={total}
      onPageChange={setPage}
      onOk={() => onOk(Array.from(selected.values()))}
      onCancel={onCancel}
    />
  )
}
