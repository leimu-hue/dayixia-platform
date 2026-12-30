import { Button, Empty, Flex, Input, Listy, Modal, Pagination, Skeleton, Space, Tag } from 'antd'
import type { ReactNode } from 'react'
import ErrorAlert from '@/components/common/feedback/ErrorAlert'

interface PickerModalProps<T> {
  title: string
  width: number
  searchPlaceholder: string
  emptyText: string
  errorTitle: string
  keyword: string
  onKeywordChange: (value: string) => void
  /** 搜索框提交：参数已去掉首尾空白 */
  onSearch: (value: string) => void
  items: T[]
  getKey: (item: T) => number
  renderItem: (item: T) => ReactNode
  selectedCount: number
  loading: boolean
  error: Error | null
  onRetry: () => void
  onSelectAll: () => void
  onClear: () => void
  page: number
  pageSize: number
  total: number
  onPageChange: (page: number) => void
  onOk: () => void
  onCancel: () => void
}

/** 服务端分页 + 关键字搜索的选择弹窗骨架：模型与技能选择共用的外壳 */
export default function PickerModal<T>({
  title,
  width,
  searchPlaceholder,
  emptyText,
  errorTitle,
  keyword,
  onKeywordChange,
  onSearch,
  items,
  getKey,
  renderItem,
  selectedCount,
  loading,
  error,
  onRetry,
  onSelectAll,
  onClear,
  page,
  pageSize,
  total,
  onPageChange,
  onOk,
  onCancel,
}: PickerModalProps<T>) {
  return (
    <Modal
      open
      title={title}
      width={width}
      okText="确定"
      cancelText="取消"
      okButtonProps={{ disabled: loading }}
      onOk={onOk}
      onCancel={onCancel}
    >
      <Flex vertical gap={12}>
        <Input.Search
          allowClear
          placeholder={searchPlaceholder}
          value={keyword}
          onChange={(event) => onKeywordChange(event.target.value)}
          onSearch={(value) => onSearch(value.trim())}
        />
        <Space wrap>
          <Button size="small" onClick={onSelectAll} disabled={items.length === 0}>
            全选当前
          </Button>
          <Button size="small" onClick={onClear} disabled={selectedCount === 0}>
            清空已选
          </Button>
          <Tag color="blue">已选 {selectedCount} 个</Tag>
        </Space>
        {error ? <ErrorAlert title={errorTitle} error={error} onRetry={onRetry} /> : null}
        {loading ? (
          <Skeleton active title={false} paragraph={{ rows: 4 }} />
        ) : items.length === 0 ? (
          error ? null : (
            <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description={emptyText} />
          )
        ) : (
          <Listy items={items} rowKey={getKey} itemRender={renderItem} />
        )}
        <Pagination
          size="small"
          current={page}
          pageSize={pageSize}
          total={total}
          showSizeChanger={false}
          onChange={onPageChange}
          style={{ alignSelf: 'flex-end' }}
        />
      </Flex>
    </Modal>
  )
}
