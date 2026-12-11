import { Sender } from '@ant-design/x'
import { App, Segmented } from 'antd'
import { useState } from 'react'
import { useAuth } from '@/context/AuthContext'
import { useAuthAction } from '@/context/useAuthAction'
import styles from '@/pages/home/HomePage.module.css'

/** 应用类型：当前仅作为入口偏好，生成能力上线后随提示词一起提交 */
const APP_TYPES = ['网页', '小程序', '工具', '游戏']

/**
 * 工作台首页：问候 + 一句话创作入口，整页唯一焦点是输入框。
 * 视觉与交互对齐 docs/demo/工作台改版/index.html 原型。
 */
export default function HomePage() {
  const { content, greeting, heroTitle, heroSub, composer, composerFoot } = styles
  const { user } = useAuth()
  const { runWithLogin } = useAuthAction()
  const [prompt, setPrompt] = useState('')
  const [appType, setAppType] = useState('网页')
  const { message } = App.useApp()

  const displayName = user ? user.nickname || user.username : ''
  const greetingText = user ? `你好，${displayName}` : '你好，访客'

  const handleSubmit = (value: string) => {
    if (!value.trim()) return
    runWithLogin(
      () => message.info('生成能力即将上线，这里很快就能直接搭建应用。'),
      '登录后即可开始搭建',
    )
  }

  return (
    <div className={content}>
      <p className={greeting}>{greetingText}</p>
      <h1 className={heroTitle}>想搭点什么？</h1>
      <p className={heroSub}>一句话描述你想搭的应用，其余的交给搭一下。</p>

      <div className={composer}>
        <Sender
          value={prompt}
          onChange={setPrompt}
          onSubmit={handleSubmit}
          placeholder="例如：做一个社区宠物医院的预约小程序，能选医生和时间段"
          autoSize={{ minRows: 3, maxRows: 8 }}
          suffix={false}
          footer={(_oriNode, { components }) => {
            const SendButton = components.SendButton
            return (
              <div className={composerFoot}>
                <Segmented
                  aria-label="应用类型"
                  options={APP_TYPES}
                  value={appType}
                  onChange={(value) => setAppType(String(value))}
                />
                <SendButton style={{ width: 44, height: 44 }} aria-label="开始搭" />
              </div>
            )
          }}
        />
      </div>
    </div>
  )
}
