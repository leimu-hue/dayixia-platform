import { useMutation, useQueryClient } from '@tanstack/react-query'
import { App } from 'antd'
import { useState } from 'react'
import { useNavigate } from 'react-router'
import { PROJECT_CACHE_PREFIX } from '@/api/cache/cacheConstant'
import { apiErrorMessage } from '@/api/client'
import { createBlankProject } from '@/api/project'
import Composer from '@/components/common/composer/Composer'
import { quickProjectName } from '@/components/project/constants'
import { useAuth } from '@/context/AuthContext'
import { useAuthAction } from '@/context/useAuthAction'
import styles from '@/pages/home/HomePage.module.css'

/** 应用类型：当前仅作为入口偏好，生成能力上线后随提示词一起提交 */
const APP_TYPES = ['网页', '小程序', '工具', '游戏']

/**
 * 工作台首页：问候 + 一句话创作入口，整页唯一焦点是输入框。
 * 使用自研 Composer，输入内容后快捷创建项目并进入会话。
 */
export default function HomePage() {
  const { content, greeting, title, subtitle, composer, appTypes, appType, appTypeActive } =
    styles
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
    <div className={content}>
      <p className={greeting}>{greetingText}</p>
      <h1 className={title}>想搭点什么？</h1>
      <p className={subtitle}>一句话描述想搭的应用，其余的交给搭一下。</p>

      <div className={composer}>
        <Composer
          value={prompt}
          onChange={setPrompt}
          onSubmit={handleSend}
          placeholder="例如：做一个社区宠物医院的预约小程序，能选医生和时间段"
          inputLabel="创作输入"
          submitLabel="发送"
          maxHeight={180}
          footer={
            <div className={appTypes} role="group" aria-label="应用类型">
              {APP_TYPES.map((item) => (
                <button
                  key={item}
                  type="button"
                  className={`${appType} ${appTypeValue === item ? appTypeActive : ''}`}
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
