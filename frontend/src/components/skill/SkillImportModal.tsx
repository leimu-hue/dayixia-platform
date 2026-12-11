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
  Tabs,
  Tag,
  Typography,
  Upload,
  type UploadFile,
} from 'antd'
import { useState } from 'react'
import { ApiError, apiErrorMessage } from '@/api/client'
import { importSkillPackage, importSkillRemote } from '@/api/skill'
import type { SkillImportCandidate, SkillImportResult } from '@/api/types/skill'
import {
  IMPORT_ACCEPT,
  IMPORT_MAX_BYTES,
  IMPORT_WARNING_LABELS,
  MONO_FONT_FAMILY,
  SOURCE_TYPE_LABELS,
} from '@/components/skill/constants'
import { formatSkillSize } from '@/components/skill/format'

/** 上传 / 远程地址两种导入方式 */
type ImportTab = 'upload' | 'remote'

/** 上传校验：与后端 40002 / 40003 的口径一致，先在前端拦一次 */
const ACCEPTED_EXTENSION = /\.(zip|md|markdown)$/i
const HTTPS_URL_PATTERN = /^https:\/\/\S+$/i

interface ImportFormValues {
  uploadPath?: string
  remoteUrl?: string
  remoteRef?: string
  remotePath?: string
  overwrite?: boolean
}

interface SkillImportModalProps {
  onClose: () => void
  /** 导入成功（含覆盖）：调用方负责刷新列表 */
  onImported: () => void
  /** 结果页「查看详情」：关闭弹窗并打开详情抽屉 */
  onOpenDetail: (skillId: number) => void
}

/** 导入结果的可展示文案：多技能包、覆盖、无变化三种口径与后端语义对齐 */
function resultSummary(result: SkillImportResult): { title: string; description: string } {
  if (result.needPath) {
    return {
      title: '需要指定技能路径',
      description: '技能包内存在多个技能，指定子路径后才会写入平台；已选中的文件无需重新选择。',
    }
  }
  const name = result.skill?.name ?? ''
  if (result.created) {
    return {
      title: '导入成功',
      description: `技能「${name}」已写入平台，可在列表中审核与启停。`,
    }
  }
  if (result.changed) {
    return {
      title: '已覆盖同名技能',
      description: `技能「${name}」的正文与资源已替换，版本更新到 rev ${result.skill?.revision ?? '-'}。`,
    }
  }
  return {
    title: '内容无变化',
    description: `技能「${name}」与当前内容一致，没有写入新版本。`,
  }
}

/** 导入技能：上传技能包或从 GitHub / HTTPS 地址导入，结果页就地展示候选与警告 */
export default function SkillImportModal({ onClose, onImported, onOpenDetail }: SkillImportModalProps) {
  const { message } = App.useApp()
  const [form] = Form.useForm<ImportFormValues>()
  const [tab, setTab] = useState<ImportTab>('upload')
  const [file, setFile] = useState<File | null>(null)
  const [pendingPath, setPendingPath] = useState<string | null>(null)
  const [submitting, setSubmitting] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [result, setResult] = useState<SkillImportResult | null>(null)
  // 上一次提交的入参：结果视图里候选重试时表单字段已卸载，取这里继续提交
  const [submittedValues, setSubmittedValues] = useState<ImportFormValues>({})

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

  /**
   * 执行导入。
   *
   * @param pathOverride 多技能包重试时的子路径：直接取候选值，避免用户手抄
   */
  const runImport = async (pathOverride?: string) => {
    setError(null)
    if (tab === 'upload' && !file) {
      setError('请先选择一个 .zip / .md / .markdown 文件')
      return
    }

    // 重试候选路径时表单已经切到结果视图、字段不再挂载，用上一次提交的入参继续
    let values: ImportFormValues
    if (pathOverride !== undefined) {
      values = submittedValues
    } else {
      try {
        await form.validateFields(
          tab === 'upload' ? ['uploadPath'] : ['remoteUrl', 'remoteRef', 'remotePath'],
        )
      } catch {
        return
      }
      values = form.getFieldsValue()
      setSubmittedValues(values)
    }

    const overwrite = values.overwrite === true
    setSubmitting(true)
    try {
      const uploadPath = pathOverride ?? values.uploadPath
      const remotePath = pathOverride ?? values.remotePath
      const remoteRef = values.remoteRef?.trim()
      const imported =
        tab === 'upload' && file
          ? await importSkillPackage({
              file,
              ...(uploadPath ? { path: uploadPath } : {}),
              overwrite,
            })
          : await importSkillRemote({
              url: (values.remoteUrl ?? '').trim(),
              ...(remoteRef ? { ref: remoteRef } : {}),
              ...(remotePath ? { path: remotePath } : {}),
              overwrite,
            })
      setResult(imported)
      setPendingPath(null)
      if (imported.skill) onImported()
    } catch (caught) {
      const suffix =
        caught instanceof ApiError && caught.code === 40906
          ? '；开启「覆盖同名技能」后重试'
          : ''
      setError(`${apiErrorMessage(caught)}${suffix}`)
    } finally {
      setSubmitting(false)
    }
  }

  /** 候选路径重试：直接带上候选子路径重新提交，已选中的本地文件无需重选 */
  const retryWithCandidate = (candidate: SkillImportCandidate) => {
    setPendingPath(candidate.path)
    void runImport(candidate.path)
  }

  const renderForm = () => (
    <>
      <Tabs
        activeKey={tab}
        onChange={(key) => {
          setTab(key as ImportTab)
          setError(null)
          setPendingPath(null)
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
                    支持 .zip / .md / .markdown，单文件不超过 10 MB；技能包内需含 SKILL.md
                  </p>
                </Upload.Dragger>
                <Form.Item
                  name="uploadPath"
                  label="包内子路径"
                  extra="技能包内有多个 SKILL.md 时必填；单文件技能可留空。"
                >
                  <Input maxLength={255} placeholder="如：skills/admin-page-builder" />
                </Form.Item>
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
                  extra="支持 GitHub 仓库 / tree / blob / raw 地址，或 HTTPS 的 .zip / .md 直链；只支持公开地址。"
                  rules={[
                    { required: true, message: '请填写远程地址' },
                    { pattern: HTTPS_URL_PATTERN, message: '只支持 https:// 地址' },
                  ]}
                >
                  <Input
                    maxLength={512}
                    placeholder="https://github.com/owner/repo/tree/main/skills/foo"
                  />
                </Form.Item>
                <Flex gap={12}>
                  <Form.Item name="remoteRef" label="分支 / 标签 / 提交" extra="留空使用默认分支。">
                    <Input maxLength={128} placeholder="main" />
                  </Form.Item>
                  <Form.Item name="remotePath" label="仓库内子路径" extra="多技能仓库可指定。">
                    <Input maxLength={255} placeholder="skills/foo" />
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

      <Form.Item
        name="overwrite"
        label="覆盖同名技能"
        extra="默认关闭；同名技能存在时会返回冲突。"
        // Checkbox 的值走 checked 而不是 value，缺这项时表单取不到勾选状态
        valuePropName="checked"
        style={{ marginTop: 12, marginBottom: 0 }}
      >
        <Checkbox>开启后替换指令正文、资源与来源，保留启停状态与排序值</Checkbox>
      </Form.Item>

      {error ? <Alert style={{ marginTop: 12 }} type="error" showIcon title={error} /> : null}
    </>
  )

  const renderResult = (imported: SkillImportResult) => {
    const summary = resultSummary(imported)
    return (
      <Flex vertical gap={12}>
        <Flex align="flex-start" gap={12}>
          <Tag color={imported.needPath ? 'warning' : 'success'} style={{ marginTop: 2 }}>
            {imported.needPath ? '待指定路径' : '已写入'}
          </Tag>
          <div>
            <Typography.Text strong style={{ fontSize: 15 }}>
              {summary.title}
            </Typography.Text>
            <Typography.Paragraph type="secondary" style={{ margin: 0, fontSize: 13 }}>
              {summary.description}
            </Typography.Paragraph>
          </div>
        </Flex>

        {imported.needPath ? (
          <Flex vertical gap={6}>
            <Typography.Text type="secondary" style={{ fontSize: 12 }}>
              候选技能（最多 5 个）
            </Typography.Text>
            {imported.candidates.length === 0 ? (
              <Typography.Text type="secondary" style={{ fontSize: 12 }}>
                未解析到候选技能，请检查技能包结构。
              </Typography.Text>
            ) : (
              imported.candidates.map((candidate) => (
                <Flex
                  key={candidate.path}
                  align="center"
                  justify="space-between"
                  gap={12}
                  style={{
                    background: 'var(--ant-color-fill-quaternary)',
                    borderRadius: 6,
                    padding: '6px 10px',
                  }}
                >
                  <div style={{ minWidth: 0 }}>
                    <div style={{ fontFamily: MONO_FONT_FAMILY, fontSize: 12.5 }}>{candidate.name}</div>
                    <Typography.Text type="secondary" style={{ fontSize: 12 }}>
                      {candidate.path}
                    </Typography.Text>
                  </div>
                  <Button
                    size="small"
                    loading={submitting && pendingPath === candidate.path}
                    onClick={() => retryWithCandidate(candidate)}
                  >
                    用该路径导入
                  </Button>
                </Flex>
              ))
            )}
          </Flex>
        ) : null}

        {imported.skill ? (
          <Descriptions
            size="small"
            column={2}
            bordered
            items={[
              {
                key: 'name',
                label: '技能名称',
                children: (
                  <span style={{ fontFamily: MONO_FONT_FAMILY }}>{imported.skill.name}</span>
                ),
              },
              {
                key: 'source',
                label: '来源',
                children: SOURCE_TYPE_LABELS[imported.skill.sourceType],
              },
              { key: 'files', label: '资源文件', children: `${imported.skill.fileCount} 个` },
              { key: 'revision', label: '当前版本', children: `rev ${imported.skill.revision}` },
              {
                key: 'size',
                label: '总大小',
                children: formatSkillSize(imported.skill.totalSize),
              },
              {
                key: 'updateTime',
                label: '更新时间',
                children: (
                  <span style={{ fontFamily: MONO_FONT_FAMILY }}>{imported.skill.updateTime}</span>
                ),
              },
            ]}
          />
        ) : null}

        <Flex vertical gap={6}>
          <Typography.Text type="secondary" style={{ fontSize: 12 }}>
            导入警告
          </Typography.Text>
          {imported.warnings.length === 0 ? (
            <Typography.Text type="secondary" style={{ fontSize: 12 }}>
              无警告。
            </Typography.Text>
          ) : (
            imported.warnings.map((warning) => (
              <Alert
                key={`${warning.code}-${warning.path}`}
                type="warning"
                showIcon
                title={`${IMPORT_WARNING_LABELS[warning.code] ?? warning.code}${
                  warning.path ? ` · ${warning.path}` : ''
                }`}
              />
            ))
          )}
        </Flex>

        {error ? <Alert type="error" showIcon title={error} /> : null}
      </Flex>
    )
  }

  return (
    <Modal
      open
      width={680}
      title="导入技能"
      mask={{ closable: false }}
      onCancel={onClose}
      footer={
        result
          ? [
              <Button key="close" onClick={onClose}>
                完成
              </Button>,
              result.skill ? (
                <Button
                  key="detail"
                  type="primary"
                  onClick={() => onOpenDetail(result.skill?.id ?? 0)}
                >
                  查看详情
                </Button>
              ) : null,
            ].filter(Boolean)
          : [
              <Button key="cancel" onClick={onClose}>
                取消
              </Button>,
              <Button
                key="submit"
                type="primary"
                loading={submitting}
                onClick={() => void runImport()}
              >
                开始导入
              </Button>,
            ]
      }
    >
      <Form<ImportFormValues>
        form={form}
        layout="vertical"
        initialValues={{ overwrite: false }}
        preserve={false}
        disabled={submitting}
      >
        {result ? renderResult(result) : renderForm()}
      </Form>
    </Modal>
  )
}
