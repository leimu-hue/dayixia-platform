import { InboxOutlined } from '@ant-design/icons'
import { Alert, App, Button, Flex, Input, Modal, Tabs, Typography, Upload, type UploadFile } from 'antd'
import { useMutation, useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { cacheKey } from '@/api/cache/cacheConstant'
import { apiErrorMessage } from '@/api/errors'
import {
  createBlankProject,
  createGithubProject,
  createZipProject,
  fetchProjectChannels,
} from '@/api/project'
import { InitSource, type ProjectDetail } from '@/api/types/project'
import {
  defaultProjectChannelId,
  formatSize,
  GITHUB_URL_PATTERN,
  githubRepoName,
  PROJECT_DESCRIPTION_MAX_LENGTH,
  PROJECT_NAME_MAX_LENGTH,
  PROJECT_ZIP_MAX_BYTES,
} from '@/components/project/constants'

const FIELD_CLASS = 'flex flex-col gap-1.5'
const LABEL_CLASS = 'text-sm font-medium text-fg'

interface CreateProjectModalProps {
  onClose: () => void
  onCreated: (project: ProjectDetail, source: InitSource) => void
}

interface CreateProjectVars {
  source: InitSource
  name: string
  description: string
  githubUrl: string
  file: File | null
  channelAccountId: number
}

/** 新建项目：空白 / 上传 zip / GitHub 仓库三种来源共用名称与描述 */
export default function CreateProjectModal({ onClose, onCreated }: CreateProjectModalProps) {
  const { message } = App.useApp()
  const [tab, setTab] = useState<InitSource>(InitSource.Blank)
  const [file, setFile] = useState<File | null>(null)
  const [githubUrl, setGithubUrl] = useState('')
  const [name, setName] = useState('')
  const [description, setDescription] = useState('')

  const channelsQuery = useQuery({
    queryKey: cacheKey.projectChannels,
    queryFn: fetchProjectChannels,
  })
  const channelAccountId = defaultProjectChannelId(channelsQuery.data ?? [])

  const createMutation = useMutation({
    mutationFn: (vars: CreateProjectVars): Promise<ProjectDetail> => {
      const payload = {
        name: vars.name,
        description: vars.description,
        channelAccountId: vars.channelAccountId,
      }
      if (vars.source === InitSource.Zip) {
        if (!vars.file) throw new Error('请选择压缩包')
        return createZipProject(vars.file, payload)
      }
      if (vars.source === InitSource.Github) {
        return createGithubProject({
          url: vars.githubUrl,
          name: vars.name,
          description: vars.description,
          channelAccountId: vars.channelAccountId,
        })
      }
      return createBlankProject(payload)
    },
    onSuccess: (project, vars) => {
      message.success(
        vars.source === InitSource.Blank ? '项目已创建' : '项目已创建，正在导入初始内容',
      )
      onCreated(project, vars.source)
    },
    onError: (error) => {
      message.error(apiErrorMessage(error))
    },
  })

  const fileList: UploadFile[] = file
    ? [{ uid: 'project-zip', name: file.name, size: file.size, status: 'done' }]
    : []

  const handleBeforeUpload = (nextFile: File): boolean => {
    if (nextFile.size > PROJECT_ZIP_MAX_BYTES) {
      message.error('压缩包超过 50MB')
      setFile(null)
      return false
    }
    setFile(nextFile)
    // 名称留空时用压缩包文件名兜底，去掉 .zip 后截到 64 字
    setName((prev) =>
      prev.trim() ? prev : nextFile.name.replace(/\.zip$/i, '').slice(0, PROJECT_NAME_MAX_LENGTH),
    )
    return false
  }

  const handleClose = () => {
    if (!createMutation.isPending) onClose()
  }

  const handleCreate = () => {
    const trimmedUrl = githubUrl.trim()
    if (channelAccountId === null) {
      message.error('当前没有可用渠道，请稍后重试')
      return
    }
    if (tab === InitSource.Zip && !file) {
      message.error('请选择压缩包')
      return
    }
    if (tab === InitSource.Github && !GITHUB_URL_PATTERN.test(trimmedUrl)) {
      message.error('仓库地址格式不正确')
      return
    }
    const fallbackName =
      tab === InitSource.Github ? githubRepoName(trimmedUrl) : '未命名项目'
    const finalName = (name.trim() || fallbackName).slice(0, PROJECT_NAME_MAX_LENGTH)
    createMutation.mutate({
      source: tab,
      name: finalName,
      description: description.trim(),
      githubUrl: trimmedUrl,
      file,
      channelAccountId,
    })
  }

  return (
    <Modal
      open
      title="新建项目"
      width={640}
      destroyOnHidden
      mask={{ closable: false }}
      onCancel={handleClose}
      footer={[
        <Button key="cancel" disabled={createMutation.isPending} onClick={handleClose}>
          取消
        </Button>,
        <Button
          key="create"
          type="primary"
          loading={createMutation.isPending}
          disabled={channelAccountId === null}
          onClick={handleCreate}
        >
          创建
        </Button>,
      ]}
    >
      <Flex vertical gap={16}>
        {channelsQuery.isLoading ? (
          <Alert type="info" showIcon title="正在加载可用渠道…" />
        ) : null}
        {channelsQuery.error ? (
          <Alert
            type="error"
            showIcon
            title="可用渠道加载失败"
            description={apiErrorMessage(channelsQuery.error)}
            action={
              <Button size="small" onClick={() => void channelsQuery.refetch()}>
                重试
              </Button>
            }
          />
        ) : null}
        {!channelsQuery.isLoading && !channelsQuery.error && channelAccountId === null ? (
          <Alert type="warning" showIcon title="当前没有可用渠道" />
        ) : null}
        <Tabs
          activeKey={tab}
          onChange={(key) => setTab(key as InitSource)}
          items={[
            {
              key: InitSource.Blank,
              label: '空白项目',
              disabled: createMutation.isPending,
              children: (
                <Alert
                  type="info"
                  showIcon
                  title="从零开始。智能体能做什么由渠道绑定的智能体决定，这里只负责建容器。"
                />
              ),
            },
            {
              key: InitSource.Zip,
              label: '上传压缩包',
              disabled: createMutation.isPending,
              children: (
                <Flex vertical gap={8}>
                  <Upload.Dragger
                    accept=".zip,application/zip"
                    maxCount={1}
                    disabled={createMutation.isPending}
                    fileList={fileList}
                    beforeUpload={handleBeforeUpload}
                    onRemove={() => {
                      setFile(null)
                      return true
                    }}
                  >
                    <p className="m-0 mb-1 text-2xl leading-none text-fg-secondary">
                      <InboxOutlined />
                    </p>
                    <p className="m-0 font-semibold">
                      把 .zip 拖到这里，或 <strong>选择文件</strong>
                    </p>
                    <p className="mt-1 mb-0 text-xs text-fg-secondary">
                      单个压缩包 ≤ 50MB，解压后 ≤ 100MB、≤ 5000 个文件
                    </p>
                  </Upload.Dragger>
                  {file ? (
                    <Typography.Text className="text-xs text-primary">
                      已选择：{file.name} · {formatSize(file.size)}
                    </Typography.Text>
                  ) : null}
                </Flex>
              ),
            },
            {
              key: InitSource.Github,
              label: 'GitHub 仓库',
              disabled: createMutation.isPending,
              children: (
                <div className={FIELD_CLASS}>
                  <label className={LABEL_CLASS} htmlFor="create-project-github-url">
                    仓库地址
                    <span className="ml-0.5 text-error">*</span>
                  </label>
                  <Input
                    id="create-project-github-url"
                    value={githubUrl}
                    disabled={createMutation.isPending}
                    placeholder="https://github.com/owner/repo"
                    onChange={(event) => setGithubUrl(event.target.value)}
                  />
                  <span className="text-xs text-fg-secondary">
                    仅支持公开仓库，导入默认分支的 zipball。
                  </span>
                </div>
              ),
            },
          ]}
        />

        <div className={FIELD_CLASS}>
          <label className={LABEL_CLASS} htmlFor="create-project-name">
            项目名称
          </label>
          <Input
            id="create-project-name"
            value={name}
            maxLength={PROJECT_NAME_MAX_LENGTH}
            disabled={createMutation.isPending}
            placeholder="未命名项目"
            onChange={(event) => setName(event.target.value)}
          />
        </div>

        <div className={FIELD_CLASS}>
          <label className={LABEL_CLASS} htmlFor="create-project-description">
            项目描述
          </label>
          <Input.TextArea
            id="create-project-description"
            value={description}
            maxLength={PROJECT_DESCRIPTION_MAX_LENGTH}
            disabled={createMutation.isPending}
            placeholder="选填，一句话说明这个项目装什么"
            rows={3}
            onChange={(event) => setDescription(event.target.value)}
          />
        </div>
      </Flex>
    </Modal>
  )
}
