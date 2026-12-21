import { Button, Result, Space, Spin } from 'antd'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useEffect, useRef } from 'react'
import { useNavigate, useSearchParams } from 'react-router'
import { PROJECT_CACHE_PREFIX } from '@/api/cache/cacheConstant'
import { ApiError, apiErrorMessage } from '@/api/errors'
import { createBlankProject, fetchProjectChannels } from '@/api/project'
import { ErrorCode } from '@/api/types/common'
import type { ProjectDetail } from '@/api/types/project'
import {
  PROJECT_NAME_MAX_LENGTH,
  trialProjectBaseName,
} from '@/components/project/constants'

const MAX_NAME_ATTEMPTS = 20

function parseChannelAccountId(raw: string | null): number | null {
  if (!raw || !/^\d+$/.test(raw)) return null
  const value = Number(raw)
  if (!Number.isSafeInteger(value) || value <= 0) return null
  return value
}

function truncateByCodePoint(value: string, maxLength: number): string {
  const points = Array.from(value)
  if (points.length <= maxLength) return value
  return points.slice(0, maxLength).join('')
}

async function createTrialProject(channelAccountId: number): Promise<ProjectDetail> {
  const options = await fetchProjectChannels()
  const channel = options.find((option) => option.id === channelAccountId)
  if (!channel) {
    throw new ApiError(ErrorCode.ChannelAccountUnavailable, '渠道不可用')
  }
  const baseName = trialProjectBaseName(channel.displayName || channel.accountKey)
  let lastConflict: unknown = null
  for (let attempt = 1; attempt <= MAX_NAME_ATTEMPTS; attempt += 1) {
    const suffix = attempt === 1 ? '' : ` ${attempt}`
    const name =
      attempt === 1
        ? baseName
        : `${truncateByCodePoint(baseName, PROJECT_NAME_MAX_LENGTH - Array.from(suffix).length)}${suffix}`
    try {
      return await createBlankProject({ name, channelAccountId })
    } catch (error) {
      if (error instanceof ApiError && error.code === ErrorCode.ProjectNameExists) {
        lastConflict = error
        continue
      }
      throw error
    }
  }
  throw lastConflict ?? new ApiError(ErrorCode.ProjectNameExists, '项目名称已存在')
}

/** 项目创建引导页：承接渠道管理试聊在新标签页中的普通项目创建并跳转现有工作台 */
export default function ProjectStartPage() {
  const [searchParams] = useSearchParams()
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const channelAccountId = parseChannelAccountId(searchParams.get('channelAccountId'))
  const startedRef = useRef(false)

  const { mutate, isError, error } = useMutation({
    mutationFn: createTrialProject,
    onSuccess: (project) => {
      void queryClient.invalidateQueries({ queryKey: PROJECT_CACHE_PREFIX.all })
      navigate(`/projects/${project.id}`, { replace: true })
    },
  })

  useEffect(() => {
    if (channelAccountId === null || startedRef.current) return
    startedRef.current = true
    mutate(channelAccountId)
  }, [channelAccountId, mutate])

  const displayError =
    channelAccountId === null
      ? '缺少有效的渠道账号参数'
      : isError
        ? apiErrorMessage(error)
        : null

  return (
    <div className="flex min-h-dvh w-full items-center justify-center bg-layout px-4">
      <div className="w-full max-w-md">
        {displayError ? (
          <div role="alert">
            <Result
              status="error"
              title="创建项目失败"
              subTitle={displayError}
              extra={
                <Space size={8} wrap>
                  {channelAccountId === null ? null : (
                    <Button type="primary" onClick={() => mutate(channelAccountId)}>
                      重试
                    </Button>
                  )}
                  <Button onClick={() => navigate('/projects')}>返回我的项目</Button>
                </Space>
              }
            />
          </div>
        ) : (
          <div className="flex flex-col items-center gap-3 text-center">
            <Spin size="large" />
            <p className="m-0 text-sm text-fg-secondary">正在创建项目…</p>
          </div>
        )}
      </div>
    </div>
  )
}
