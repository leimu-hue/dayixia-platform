import { InboxOutlined } from '@ant-design/icons'
import {
  Alert,
  App,
  Button,
  Checkbox,
  Descriptions,
  Flex,
  Form,
  Input,
  Modal,
  Spin,
  Switch,
  Tabs,
  Tag,
  Typography,
  Upload,
  type UploadFile,
} from 'antd'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { AI_CACHE_PREFIX, cacheKey } from '@/api/cache/cacheConstant'
import { ApiError, apiErrorMessage } from '@/api/client'
import {
  abandonSkillBatch,
  commitSkillBatch,
  fetchResumableSkillBatches,
  fetchSkillBatch,
  prepareSkillBatchRemote,
  prepareSkillBatchUpload,
} from '@/api/skill'
import type {
  SkillBatch,
  SkillBatchCandidate,
  SkillBatchCommitResult,
  SkillBatchItemResult,
} from '@/api/types/skill'
import { SkillBatchStatus, SkillCandidateStatus } from '@/api/types/skill'
import {
  BATCH_STATUS_COLORS,
  BATCH_STATUS_LABELS,
  CANDIDATE_PAGE_SIZE,
  CANDIDATE_STATUS_LABELS,
  IMPORT_ACCEPT,
  IMPORT_MAX_BYTES,
  IMPORT_WARNING_LABELS,
  ITEM_STATUS_COLORS,
  ITEM_STATUS_LABELS,
  MONO_FONT_FAMILY,
  SOURCE_TYPE_LABELS,
  isItemRetryable,
} from '@/components/skill/constants'
import { formatSkillSize } from '@/components/skill/format'
import ResumeBatchCard from '@/components/skill/ResumeBatchCard'

/** 上传 / 远程地址两种准备方式 */
type PrepareTab = 'upload' | 'remote'

/** 上传校验：与后端 40002 / 40003 的口径一致，先在前端拦一次 */
const ACCEPTED_EXTENSION = /\.(zip|md|markdown)$/i
const HTTPS_URL_PATTERN = /^https:\/\/\S+$/i
interface PrepareFormValues {
  remoteUrl?: string
  remoteRef?: string
  remotePath?: string
}

interface SkillImportModalProps {
  /** 传入时仅允许提交名称完全匹配的候选，用于更新指定技能的 edit 草稿 */
  targetSkillName?: string
  /** 编辑页固定覆盖该技能的编辑草稿 */
  forceOverwrite?: boolean
  onClose: () => void
  /** 有技能写入平台：调用方负责刷新列表 */
  onImported: () => void
  /** 结果页「查看详情」：关闭弹窗并打开详情抽屉 */
  onOpenDetail: (skillId: number, versionId?: number) => void
}

/** 首次勾选口径：全部可提交候选；`PARTIAL` 批次按候选的最近结果只勾失败项 */
function defaultSelection(batch: SkillBatch, targetSkillName?: string): string[] {
  const retryOnly = batch.status === SkillBatchStatus.Partial
  return batch.candidates
    .filter((candidate) => candidate.status === SkillCandidateStatus.Ready)
    .filter((candidate) => !targetSkillName || candidate.name === targetSkillName)
    .filter((candidate) => !retryOnly || isItemRetryable(candidate.lastResult))
    .map((candidate) => candidate.candidateId)
}

/** 候选行的展示名：名称为空（解析失败）时回落到路径末段 */
function candidateLabel(candidate: SkillBatchCandidate): string {
  if (candidate.name) return candidate.name
  const segments = candidate.path.split('/').filter(Boolean)
  return segments[segments.length - 1] ?? ''
}

/**
 * 导入技能：准备 → 勾选 → 一次提交 → 逐项结果。
 *
 * <p>打开时先查可继续批次；`batchId` 只保留在组件内，页面刷新或换设备后由列表接口重新取回，
 * 不做浏览器持久化。候选分页按 `candidatePage` 从服务端取回，勾选状态只在前端记录。
 */
export default function SkillImportModal({
  targetSkillName,
  forceOverwrite = false,
  onClose,
  onImported,
  onOpenDetail,
}: SkillImportModalProps) {
  const { message } = App.useApp()
  const queryClient = useQueryClient()
  const [form] = Form.useForm<PrepareFormValues>()
  const [tab, setTab] = useState<PrepareTab>('upload')
  const [file, setFile] = useState<File | null>(null)
  const [batch, setBatch] = useState<SkillBatch | null>(null)
  const [commit, setCommit] = useState<SkillBatchCommitResult | null>(null)
  const [selected, setSelected] = useState<string[]>([])
  const [overwrite, setOverwrite] = useState(forceOverwrite)
  const [error, setError] = useState<string | null>(null)
  const [pageLoading, setPageLoading] = useState(false)

  const resumableQuery = useQuery({
    queryKey: cacheKey.skillBatches,
    queryFn: fetchResumableSkillBatches,
  })
  const resumable = resumableQuery.data?.batches[0]

  const refreshResumable = () => {
    void queryClient.invalidateQueries({ queryKey: AI_CACHE_PREFIX.skillBatches })
  }

  const clearBatch = () => {
    setBatch(null)
    setCommit(null)
    setSelected([])
    setError(null)
  }

  /** 批次类错误统一处理：过期与已清理一律回到准备表单，并刷新可继续列表 */
  const handleBatchError = (caught: unknown) => {
    if (caught instanceof ApiError && (caught.code === 42229 || caught.code === 42230)) {
      clearBatch()
      refreshResumable()
    }
    setError(apiErrorMessage(caught))
  }

  const prepareMutation = useMutation({
    mutationFn: async (values: PrepareFormValues) => {
      if (tab === 'upload') {
        if (!file) throw new ApiError(-1, '请先选择一个 .zip / .md / .markdown 文件')
        return prepareSkillBatchUpload(file)
      }
      const ref = values.remoteRef?.trim()
      const path = values.remotePath?.trim()
      return prepareSkillBatchRemote({
        url: values.remoteUrl?.trim() ?? '',
        ...(ref ? { ref } : {}),
        ...(path ? { path } : {}),
      })
    },
    onSuccess: (prepared) => {
      setError(null)
      setBatch(prepared)
      setCommit(null)
      setSelected(defaultSelection(prepared, targetSkillName))
      refreshResumable()
    },
    onError: (caught) => {
      // 42233：已有未完成批次，刷新列表让「继续上次准备」卡片出现
      if (caught instanceof ApiError && caught.code === 42233) refreshResumable()
      setError(apiErrorMessage(caught))
    },
  })

  const resumeMutation = useMutation({
    mutationFn: (batchId: string) => fetchSkillBatch(batchId),
    onSuccess: (detail) => {
      setError(null)
      setCommit(null)
      setBatch(detail)
      setSelected(defaultSelection(detail, targetSkillName))
    },
    onError: handleBatchError,
  })

  const abandonMutation = useMutation({
    mutationFn: (batchId: string) => abandonSkillBatch(batchId),
    onSuccess: () => {
      setError(null)
      refreshResumable()
    },
    onError: handleBatchError,
  })

  const commitMutation = useMutation({
    mutationFn: (candidateIds: string[]) => {
      if (!batch) throw new ApiError(-1, '暂存批次已失效，请重新准备')
      return commitSkillBatch(batch.batchId, {
        candidateIds,
        overwrite: forceOverwrite || overwrite,
      })
    },
    onSuccess: (result) => {
      setError(null)
      setCommit(result)
      if (result.succeeded > 0) onImported()
      // 提交后候选的最近结果已变化，重新取回当前批次状态
      void fetchSkillBatch(batch?.batchId ?? '', batch?.candidatePage ?? 1, CANDIDATE_PAGE_SIZE)
        .then((detail) => {
          setBatch(detail)
          setSelected(defaultSelection(detail, targetSkillName))
        })
        .catch(() => refreshResumable())
    },
    onError: handleBatchError,
  })

  const fileList: UploadFile[] = file
    ? [{ uid: 'skill-package', name: file.name, size: file.size, status: 'done' }]
    : []

  const handleBeforeUpload = (nextFile: File): boolean => {
    if (!ACCEPTED_EXTENSION.test(nextFile.name)) {
      message.error('文件类型不支持：只接受 .zip / .md / .markdown')
      return false
    }
    if (nextFile.size > IMPORT_MAX_BYTES) {
      message.error('文件大小超过限制：单文件不超过 10 MB')
      return false
    }
    setFile(nextFile)
    setError(null)
    return false
  }

  const submitPrepare = async () => {
    setError(null)
    if (tab === 'upload' && !file) {
      setError('请先选择一个 .zip / .md / .markdown 文件')
      return
    }
    if (tab === 'remote') {
      try {
        await form.validateFields(['remoteUrl', 'remoteRef', 'remotePath'])
      } catch {
        return
      }
    }
    prepareMutation.mutate(form.getFieldsValue())
  }

  /** 候选翻页：按页从服务端取回，勾选状态保留在组件内 */
  const loadPage = async (nextPage: number) => {
    if (!batch || nextPage < 1) return
    setPageLoading(true)
    setError(null)
    try {
      const detail = await fetchSkillBatch(batch.batchId, nextPage, CANDIDATE_PAGE_SIZE)
      setBatch(detail)
      setSelected((prev) =>
        Array.from(new Set([...prev, ...defaultSelection(detail, targetSkillName)])),
      )
    } catch (caught) {
      handleBatchError(caught)
    } finally {
      setPageLoading(false)
    }
  }

  const submitCommit = () => {
    if (selected.length === 0) {
      setError('请至少勾选一个候选技能')
      return
    }
    commitMutation.mutate(selected)
  }

  /** 只重试失败项：成功项重复提交会被记为「无变化」，但没必要再写一遍 */
  const retryFailed = () => {
    if (!commit) return
    const failedCandidateIds = commit.items
      .filter((item) => isItemRetryable(item.status))
      .map((item) => item.candidateId)
    if (failedCandidateIds.length === 0) return
    commitMutation.mutate(failedCandidateIds)
  }

  const renderPrepare = () => (
    <>
      <Tabs
        activeKey={tab}
        onChange={(key) => {
          setTab(key as PrepareTab)
          setError(null)
        }}
        items={[
          {
            key: 'upload',
            label: '上传技能包',
            children: (
              <Flex vertical gap={12}>
                <Upload.Dragger
                  accept={IMPORT_ACCEPT}
                  maxCount={1}
                  fileList={fileList}
                  beforeUpload={handleBeforeUpload}
                  onRemove={() => {
                    setFile(null)
                    return true
                  }}
                >
                  <p
                    style={{
                      margin: '0 0 4px',
                      fontSize: 22,
                      color: 'var(--ant-color-text-secondary)',
                    }}
                  >
                    <InboxOutlined />
                  </p>
                  <p style={{ margin: 0, fontWeight: 600 }}>
                    拖拽 ZIP / Markdown 到这里，或点击选择文件
                  </p>
                  <p style={{ margin: 0, color: 'var(--ant-color-text-secondary)', fontSize: 12 }}>
                    支持 .zip / .md / .markdown，单文件不超过 10 MB；平台会先扫描出可勾选的技能
                  </p>
                </Upload.Dragger>
                <Alert
                  type="info"
                  showIcon
                  title="准备后不会立即写入"
                  description="平台先扫描技能包并生成候选清单，勾选确认后才写入平台；同一时间只能有一个未完成的准备结果。"
                />
              </Flex>
            ),
          },
          {
            key: 'remote',
            label: '远程地址',
            children: (
              <Flex vertical gap={12}>
                <Form.Item
                  name="remoteUrl"
                  label="来源地址"
                  extra="支持 GitHub 仓库 / tree / blob / raw 地址，或 HTTPS 的 .zip / SKILL.md 直链；只支持公开地址。"
                  rules={[
                    { required: true, message: '请填写远程地址' },
                    { pattern: HTTPS_URL_PATTERN, message: '只支持 https:// 地址' },
                  ]}
                >
                  <Input
                    maxLength={512}
                    placeholder="https://github.com/owner/repo/tree/main/skills"
                  />
                </Form.Item>
                <Flex gap={12}>
                  <Form.Item name="remoteRef" label="分支 / 标签 / 提交" extra="留空使用默认分支。">
                    <Input maxLength={128} placeholder="main" />
                  </Form.Item>
                  <Form.Item
                    name="remotePath"
                    label="来源内子目录"
                    extra="限定扫描范围，范围内仍全量产出候选。"
                  >
                    <Input maxLength={255} placeholder="skills" />
                  </Form.Item>
                </Flex>
                <Alert
                  type="info"
                  showIcon
                  title="示例"
                  description={
                    <span style={{ fontFamily: MONO_FONT_FAMILY, fontSize: 12 }}>
                      https://github.com/dayixia/skills/tree/main/admin-page-builder
                    </span>
                  }
                />
              </Flex>
            ),
          },
        ]}
      />

      {error ? <Alert style={{ marginTop: 12 }} type="error" showIcon title={error} /> : null}
    </>
  )

  const renderCandidates = () => {
    if (!batch) return null
    const submittable = batch.candidates
      .filter((candidate) => candidate.status === SkillCandidateStatus.Ready)
      .filter((candidate) => !targetSkillName || candidate.name === targetSkillName)
    const totalPages = Math.max(1, Math.ceil(batch.candidateTotal / CANDIDATE_PAGE_SIZE))
    return (
      <Flex vertical gap={12}>
        <Flex align="center" justify="space-between" gap={12}>
          <Flex align="center" gap={8} style={{ minWidth: 0 }}>
            <Tag color={BATCH_STATUS_COLORS[batch.status]}>{BATCH_STATUS_LABELS[batch.status]}</Tag>
            <Typography.Text type="secondary" style={{ fontSize: 12 }}>
              {SOURCE_TYPE_LABELS[batch.sourceType]} · 候选 {batch.candidateTotal} 个
            </Typography.Text>
          </Flex>
          <Typography.Text type="secondary" style={{ fontSize: 12 }}>
            有效期至 {batch.expiresAt || '—'}
          </Typography.Text>
        </Flex>

        {batch.warnings.length > 0 ? (
          <Flex vertical gap={6}>
            {batch.warnings.map((warning) => (
              <Alert
                key={`${warning.code}-${warning.path}`}
                type="warning"
                showIcon
                title={`${IMPORT_WARNING_LABELS[warning.code] ?? warning.code}${
                  warning.path ? ` · ${warning.path}` : ''
                }`}
              />
            ))}
          </Flex>
        ) : null}

        {submittable.length === 0 ? (
          <Alert
            type="warning"
            showIcon
            title="没有可提交的候选技能"
            description={
              targetSkillName
                ? `当前来源中没有找到名称为「${targetSkillName}」的可提交技能。`
                : '技能包内没有找到可解析的 SKILL.md；请放弃本次准备后重新上传或调整来源。'
            }
          />
        ) : (
          <>
            <Flex align="center" justify="space-between">
              <Checkbox
                checked={submittable.every((candidate) => selected.includes(candidate.candidateId))}
                indeterminate={
                  submittable.some((candidate) => selected.includes(candidate.candidateId)) &&
                  !submittable.every((candidate) => selected.includes(candidate.candidateId))
                }
                onChange={(event) => {
                  const pageCandidateIds = submittable.map((candidate) => candidate.candidateId)
                  setSelected((prev) =>
                    event.target.checked
                      ? Array.from(new Set([...prev, ...pageCandidateIds]))
                      : prev.filter((candidateId) => !pageCandidateIds.includes(candidateId)),
                  )
                }}
              >
                本页全选
              </Checkbox>
              <Typography.Text type="secondary" style={{ fontSize: 12 }}>
                已勾选 {selected.length} 项
              </Typography.Text>
            </Flex>

            <Flex vertical gap={8}>
              {batch.candidates.map((candidate) => {
                const checked = selected.includes(candidate.candidateId)
                const nameMismatch =
                  targetSkillName !== undefined && candidate.name !== targetSkillName
                const disabled = candidate.status !== SkillCandidateStatus.Ready || nameMismatch
                return (
                  <Flex
                    key={candidate.candidateId}
                    align="center"
                    justify="space-between"
                    gap={12}
                    style={{
                      background: 'var(--ant-color-fill-quaternary)',
                      borderRadius: 6,
                      padding: '6px 10px',
                    }}
                  >
                    <Checkbox
                      checked={checked}
                      disabled={disabled}
                      onChange={(event) =>
                        setSelected((prev) =>
                          event.target.checked
                            ? [...prev, candidate.candidateId]
                            : prev.filter((candidateId) => candidateId !== candidate.candidateId),
                        )
                      }
                    >
                      <div style={{ minWidth: 0 }}>
                        <div style={{ fontFamily: MONO_FONT_FAMILY, fontSize: 12.5 }}>
                          {candidateLabel(candidate) || '（未命名技能）'}
                        </div>
                        <Typography.Text type="secondary" style={{ fontSize: 12 }}>
                          {candidate.path || '技能包根目录'} · {candidate.fileCount} 个文件
                          {nameMismatch ? ' · 与当前技能名称不匹配' : ''}
                        </Typography.Text>
                      </div>
                    </Checkbox>
                    <Flex align="center" gap={6}>
                      {candidate.lastResult ? (
                        <Tag color={ITEM_STATUS_COLORS[candidate.lastResult]}>
                          {ITEM_STATUS_LABELS[candidate.lastResult]}
                        </Tag>
                      ) : null}
                      {nameMismatch && candidate.status === SkillCandidateStatus.Ready ? (
                        <Tag color="error">名称不匹配</Tag>
                      ) : disabled ? (
                        <Tag color="error">{CANDIDATE_STATUS_LABELS[candidate.status]}</Tag>
                      ) : null}
                    </Flex>
                  </Flex>
                )
              })}
            </Flex>

            {totalPages > 1 ? (
              <Flex align="center" justify="space-between">
                <Typography.Text type="secondary" style={{ fontSize: 12 }}>
                  第 {batch.candidatePage} / {totalPages} 页
                  {batch.hiddenCount > 0 ? `，另有 ${batch.hiddenCount} 个未展示` : ''}
                </Typography.Text>
                <Flex gap={8}>
                  <Button
                    size="small"
                    disabled={pageLoading || batch.candidatePage <= 1}
                    onClick={() => void loadPage(batch.candidatePage - 1)}
                  >
                    上一页
                  </Button>
                  <Button
                    size="small"
                    disabled={pageLoading || batch.candidatePage >= totalPages}
                    onClick={() => void loadPage(batch.candidatePage + 1)}
                  >
                    下一页
                  </Button>
                </Flex>
              </Flex>
            ) : null}

            <Flex align="center" gap={8}>
              <Switch
                size="small"
                checked={forceOverwrite || overwrite}
                disabled={forceOverwrite}
                onChange={setOverwrite}
              />
              <Typography.Text style={{ fontSize: 13 }}>
                {forceOverwrite ? `覆盖技能「${targetSkillName}」的 edit 草稿` : '覆盖同名技能'}
              </Typography.Text>
              {!forceOverwrite ? (
                <Typography.Text type="secondary" style={{ fontSize: 12 }}>
                  默认关闭；关闭时同名项记为冲突
                </Typography.Text>
              ) : null}
            </Flex>
          </>
        )}

        {error ? <Alert type="error" showIcon title={error} /> : null}
      </Flex>
    )
  }

  const renderItem = (item: SkillBatchItemResult) => (
    <Flex
      key={item.candidateId}
      vertical
      gap={4}
      style={{
        background: 'var(--ant-color-fill-quaternary)',
        borderRadius: 6,
        padding: '6px 10px',
      }}
    >
      <Flex align="center" justify="space-between" gap={12}>
        <span style={{ fontFamily: MONO_FONT_FAMILY, fontSize: 12.5, minWidth: 0 }}>
          {item.name || item.path || '技能包根目录'}
        </span>
        <Tag color={ITEM_STATUS_COLORS[item.status]}>{ITEM_STATUS_LABELS[item.status]}</Tag>
      </Flex>
      {item.errorMessage ? (
        <Typography.Text type="danger" style={{ fontSize: 12 }}>
          {item.errorMessage}
          {item.errorCode === 40906 ? '；开启「覆盖同名技能」后重试' : ''}
        </Typography.Text>
      ) : null}
      {item.skill ? (
        <Typography.Text type="secondary" style={{ fontSize: 12 }}>
          资源 {item.skill.fileCount} 个 · 总大小 {formatSkillSize(item.skill.totalSize)} · 当前版本 rev{' '}
          {item.skill.revision}
        </Typography.Text>
      ) : null}
      {item.warnings.map((warning) => (
        <Typography.Text key={`${warning.code}-${warning.path}`} type="warning" style={{ fontSize: 12 }}>
          {IMPORT_WARNING_LABELS[warning.code] ?? warning.code}
          {warning.path ? ` · ${warning.path}` : ''}
        </Typography.Text>
      ))}
    </Flex>
  )

  const renderResult = (result: SkillBatchCommitResult) => {
    const retryable = result.items.filter((item) => isItemRetryable(item.status))
    const hasNameConflict = result.items.some((item) => item.errorCode === 40906)
    return (
      <Flex vertical gap={12}>
        <Flex align="flex-start" gap={12}>
          <Tag color={result.failed === 0 ? 'success' : 'warning'} style={{ marginTop: 2 }}>
            {result.failed === 0 ? '全部成功' : '部分成功'}
          </Tag>
          <div>
            <Typography.Text strong style={{ fontSize: 15 }}>
              {result.failed === 0
                ? `已写入 ${result.succeeded} 个技能`
                : `成功 ${result.succeeded} 个，失败 ${result.failed} 个`}
            </Typography.Text>
            <Typography.Paragraph type="secondary" style={{ margin: 0, fontSize: 13 }}>
              {result.failed === 0
                ? '技能已写入平台，可在列表中审核与启停。'
                : '失败项不影响已成功的技能；可在有效期内只重试失败项，或先修正来源后重新准备。'}
            </Typography.Paragraph>
          </div>
        </Flex>

        <Descriptions
          size="small"
          column={3}
          bordered
          items={[
            { key: 'total', label: '提交项', children: `${result.total} 个` },
            { key: 'succeeded', label: '成功', children: `${result.succeeded} 个` },
            { key: 'failed', label: '失败', children: `${result.failed} 个` },
          ]}
        />

        <Flex vertical gap={8}>
          {result.items.map((item) => renderItem(item))}
        </Flex>

        {retryable.length > 0 && hasNameConflict ? (
          <Flex align="center" gap={8}>
            <Switch
              size="small"
              checked={forceOverwrite || overwrite}
              disabled={forceOverwrite}
              onChange={setOverwrite}
            />
            <Typography.Text style={{ fontSize: 13 }}>覆盖同名技能</Typography.Text>
            <Typography.Text type="secondary" style={{ fontSize: 12 }}>
              开启后重试会覆盖同名技能的 edit 草稿
            </Typography.Text>
          </Flex>
        ) : null}

        {retryable.length > 0 ? (
          <Flex justify="flex-end">
            <Button loading={commitMutation.isPending} onClick={retryFailed}>
              只重试失败项（{retryable.length}）
            </Button>
          </Flex>
        ) : null}

        {error ? <Alert type="error" showIcon title={error} /> : null}
      </Flex>
    )
  }

  const footer = () => {
    if (commit) {
      const created = commit.items.find((item) => item.skill !== null)?.skill
      return [
        <Button key="close" onClick={onClose}>
          完成
        </Button>,
        created ? (
          <Button
            key="detail"
            type="primary"
            onClick={() => onOpenDetail(created.id, created.editVersionId || undefined)}
          >
            查看详情
          </Button>
        ) : null,
      ].filter(Boolean)
    }
    if (batch) {
      return [
        <Button
          key="abandon"
          danger
          loading={abandonMutation.isPending}
          onClick={() => abandonMutation.mutate(batch.batchId, { onSuccess: clearBatch })}
        >
          放弃本次准备
        </Button>,
        <Button
          key="commit"
          type="primary"
          loading={commitMutation.isPending}
          disabled={selected.length === 0}
          onClick={submitCommit}
        >
          提交 {selected.length} 项
        </Button>,
      ]
    }
    if (resumable) {
      // 「继续上次准备」卡片自带操作按钮，底部只保留取消
      return [
        <Button key="cancel" onClick={onClose}>
          取消
        </Button>,
      ]
    }
    return [
      <Button key="cancel" onClick={onClose}>
        取消
      </Button>,
      <Button key="prepare" type="primary" loading={prepareMutation.isPending} onClick={() => void submitPrepare()}>
        开始准备
      </Button>,
    ]
  }

  const body = () => {
    if (resumableQuery.isLoading) {
      return (
        <Flex justify="center" style={{ padding: 32 }}>
          <Spin />
        </Flex>
      )
    }
    if (commit) return renderResult(commit)
    if (batch) return renderCandidates()
    if (resumable) {
      return (
        <ResumeBatchCard
          batch={resumable}
          restarting={abandonMutation.isPending}
          onResume={() => resumeMutation.mutate(resumable.batchId)}
          onRestart={() => abandonMutation.mutate(resumable.batchId)}
        />
      )
    }
    // 查询失败时不能当作「没有未完成批次」：表单照给，但要说清「有没有被挡住」现在判断不了
    return (
      <>
        {resumableQuery.isError ? (
          <Alert
            type="error"
            showIcon
            style={{ marginBottom: 12 }}
            title="无法获取未完成的导入准备"
            description={apiErrorMessage(resumableQuery.error)}
            action={
              <Button size="small" onClick={() => void resumableQuery.refetch()}>
                重试
              </Button>
            }
          />
        ) : null}
        {renderPrepare()}
      </>
    )
  }

  return (
    <Modal open width={680} title="导入技能" mask={{ closable: false }} onCancel={onClose} footer={footer()}>
      <Form<PrepareFormValues> form={form} layout="vertical" preserve={false}>
        {body()}
      </Form>
    </Modal>
  )
}
