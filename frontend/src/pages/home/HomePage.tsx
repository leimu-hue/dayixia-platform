import { useMutation, useQueryClient } from '@tanstack/react-query'
import { App } from 'antd'
import { useState } from 'react'
import { useNavigate } from 'react-router'
import { PROJECT_CACHE_PREFIX } from '@/api/cache/cacheConstant'
import { apiErrorMessage } from '@/api/client'
import { createBlankProject } from '@/api/project'
import Composer from '@/components/common/composer/Composer'
import { cn } from '@/components/common/shared/cn'
import { quickProjectName } from '@/components/project/constants'
import { useAuth } from '@/context/AuthContext'
import { useAuthAction } from '@/context/useAuthAction'

/** 应用类型：当前仅作为入口偏好，生成能力上线后随提示词一起提交 */
const APP_TYPES = ['网页', '小程序', '工具', '游戏']

const APP_TYPE_CLASS =
  'cursor-pointer rounded-full border border-transparent bg-transparent px-2.5 py-1 text-xs leading-normal text-fg-secondary transition-[background-color,border-color,color] duration-200 ease-out hover:bg-fill-tertiary hover:text-fg'
const APP_TYPE_ACTIVE_CLASS = 'border-primary-border bg-primary-bg text-primary'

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

  const createProjectMutation = useMutation({
    mutationFn: (content: string) =>
      createBlankProject({ name: quickProjectName(content) }),
    onSuccess: (project, content) => {
      void queryClient.invalidateQueries({ queryKey: PROJECT_CACHE_PREFIX.all })
      navigate(`/projects/${project.id}`, { state: { initialPrompt: content } })
    },
    onError: (error) => {
      message.error(apiErrorMessage(error))
    },
  })

  const displayName = user ? user.nickname || user.username : ''
  const greetingText = user ? `你好，${displayName}` : '你好，访客'

  const startProject = async (content: string) => {
    try {
      await createProjectMutation.mutateAsync(content)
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
    <div className="mx-auto box-border flex min-h-[calc(100dvh-56px)] w-full max-w-280 flex-col justify-center px-4 pt-7 pb-12 text-center md:min-h-dvh md:px-8 md:py-10">
      <p className="m-0 text-sm text-fg-secondary">{greetingText}</p>
      <h1 className="mt-2.5 mb-0 text-2xl leading-tight font-bold text-fg md:text-3xl">
        想搭点什么？
      </h1>
      <p className="mt-2 mb-7 text-sm leading-relaxed text-fg-secondary">
        一句话描述想搭的应用，其余的交给搭一下。
      </p>

      <div className="w-full max-w-205 self-center text-left">
        <Composer
          value={prompt}
          onChange={setPrompt}
          onSubmit={handleSend}
          placeholder="例如：做一个社区宠物医院的预约小程序，能选医生和时间段"
          inputLabel="创作输入"
          submitLabel="发送"
          maxHeight={180}
          footer={
            <div
              className="flex flex-none items-center gap-1"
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
