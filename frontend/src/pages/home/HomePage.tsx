import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { App } from 'antd'
import { useState } from 'react'
import { useNavigate } from 'react-router'
import { PROJECT_CACHE_PREFIX, cacheKey } from '@/api/cache/cacheConstant'
import { apiErrorMessage } from '@/api/errors'
import { createBlankProject, fetchProjectChannels } from '@/api/project'
import Composer from '@/components/common/composer/Composer'
import { cn } from '@/components/common/shared/cn'
import { defaultProjectChannelId, quickProjectName } from '@/components/project/constants'
import { useAuth } from '@/context/AuthContext'
import { useAuthAction } from '@/context/useAuthAction'

/** 应用类型：当前仅作为入口偏好，生成能力上线后随提示词一起提交 */
const APP_TYPES = ['网页', '小程序', '工具', '游戏']

const APP_TYPE_CLASS =
  'cursor-pointer rounded-md border-0 bg-transparent px-3 py-1 text-xs leading-normal text-fg-secondary transition-colors duration-200 ease-out hover:text-fg'
const APP_TYPE_ACTIVE_CLASS = 'bg-container font-medium text-fg shadow-tertiary'

/**
 * 工作台首页：问候 + 一句话创作入口，整页唯一焦点是输入框。
 * 使用自研 Composer，输入内容后快捷创建项目并进入会话。
 */
export default function HomePage() {
  const { user, status } = useAuth()
  const { runWithLogin } = useAuthAction()
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const [prompt, setPrompt] = useState('')
  const [appTypeValue, setAppTypeValue] = useState('网页')
  const { message } = App.useApp()

  const channelsQuery = useQuery({
    queryKey: cacheKey.projectChannels,
    queryFn: fetchProjectChannels,
    enabled: status === 'authenticated',
  })

  const createProjectMutation = useMutation({
    mutationFn: (vars: { content: string; channelAccountId: number }) =>
      createBlankProject({
        name: quickProjectName(vars.content),
        channelAccountId: vars.channelAccountId,
      }),
    onSuccess: (project, vars) => {
      void queryClient.invalidateQueries({ queryKey: PROJECT_CACHE_PREFIX.all })
      navigate(`/projects/${project.id}`, { state: { initialPrompt: vars.content } })
    },
    onError: (error) => {
      message.error(apiErrorMessage(error))
    },
  })

  const displayName = user ? user.nickname || user.username : ''
  const greetingText = user ? `你好，${displayName}` : '你好，访客'

  const startProject = async (content: string) => {
    let channelAccountId: number | null
    try {
      const options =
        channelsQuery.data ?? (await fetchProjectChannels())
      channelAccountId = defaultProjectChannelId(options)
    } catch (error) {
      message.error(apiErrorMessage(error))
      return
    }
    if (channelAccountId === null) {
      message.error('当前没有可用渠道，请稍后重试')
      return
    }
    try {
      await createProjectMutation.mutateAsync({ content, channelAccountId })
    } catch {
      // onError 已提示接口错误，保留首页输入内容方便重试
    }
  }

  const handleSend = async (rawValue: string) => {
    const content = rawValue.trim()
    if (!content) {
      message.error('请输入想搭建的内容')
      return
    }
    if (status !== 'authenticated') {
      runWithLogin(() => undefined, '登录后即可开始搭建')
      return
    }
    if (createProjectMutation.isPending) return
    await startProject(content)
  }

  return (
    /*
     * 首页内容区：窄屏顶部有 56px 导航栏，最小高度按视口减导航计算；
     * 父级 main 是 flex 容器，显式给宽并配合 align-self 居中。
     */
    <div className="relative isolate mx-auto box-border flex min-h-[calc(100dvh-56px)] w-full max-w-176 flex-col justify-center overflow-hidden px-4 pt-10 pb-16 text-center md:min-h-dvh md:px-4 md:py-12">
      <div
        className="pointer-events-none absolute inset-0 -z-10 bg-[radial-gradient(ellipse_at_center,var(--ant-color-primary-bg)_0%,transparent_65%)] opacity-70"
        aria-hidden="true"
      />
      <p className="m-0 text-sm text-fg-secondary">{greetingText}</p>
      <h1 className="mt-2.5 mb-0 text-[28px] leading-[1.2] font-bold tracking-tight text-fg md:text-4xl">
        想搭点什么？
      </h1>
      <p className="mt-2.5 mb-7 text-sm leading-relaxed text-fg-secondary md:text-base">
        一句话描述想搭的应用，其余的交给搭一下。
      </p>

      <div className="w-full self-center text-left">
        <Composer
          value={prompt}
          onChange={setPrompt}
          onSubmit={handleSend}
          placeholder="例如：做一个社区宠物医院的预约小程序，能选医生和时间段"
          inputLabel="创作输入"
          submitLabel="发送"
          maxHeight={180}
          className="rounded-2xl border-border-secondary bg-container px-4 pt-3.5 pb-3 shadow-tertiary"
          textareaClassName="min-h-12"
          submitSize="large"
          disableWhenEmpty
          footer={
            <div
              className="inline-flex items-center gap-0.5 rounded-lg bg-fill-tertiary p-1"
              role="group"
              aria-label="应用类型"
            >
              {APP_TYPES.map((item) => (
                <button
                  key={item}
                  type="button"
                  className={cn(
                    APP_TYPE_CLASS,
                    appTypeValue === item && APP_TYPE_ACTIVE_CLASS,
                  )}
                  aria-pressed={appTypeValue === item}
                  onClick={() => setAppTypeValue(item)}
                >
                  {item}
                </button>
              ))}
            </div>
          }
        />
      </div>
    </div>
  )
}
