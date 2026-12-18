import ButtonTabGroup from '@ant-design/agentic-ui/dist/ChatBootPage/ButtonTabGroup.js'
import Title from '@ant-design/agentic-ui/dist/ChatBootPage/Title.js'
import { MarkdownInputField } from '@ant-design/agentic-ui/dist/MarkdownInputField/MarkdownInputField.js'
import { App } from 'antd'
import { useState } from 'react'
import { useAuth } from '@/context/AuthContext'
import { useAuthAction } from '@/context/useAuthAction'
import styles from '@/pages/home/HomePage.module.css'

/** 应用类型：当前仅作为入口偏好，生成能力上线后随提示词一起提交 */
const APP_TYPES = ['网页', '小程序', '工具', '游戏']

const APP_TYPE_ITEMS = APP_TYPES.map((item) => ({ key: item, label: item }))

/**
 * 工作台首页：问候 + 一句话创作入口，整页唯一焦点是输入框。
 * 使用 agentic-ui 的对话启动组件与 Markdown 输入框，后续会话能力直接在其上扩展。
 */
export default function HomePage() {
  const { content, greeting, composer } = styles
  const { user } = useAuth()
  const { runWithLogin } = useAuthAction()
  const [prompt, setPrompt] = useState('')
  const [appType, setAppType] = useState('网页')
  const { message } = App.useApp()

  const displayName = user ? user.nickname || user.username : ''
  const greetingText = user ? `你好，${displayName}` : '你好，访客'

  const handleSend = async () => {
    runWithLogin(
      () => message.info('生成能力即将上线，这里很快就能直接搭建应用。'),
      '登录后即可开始搭建',
    )
  }

  return (
    <div className={content}>
      <p className={greeting}>{greetingText}</p>
      <Title title="想搭点什么？" subtitle="一句话描述你想搭的应用，其余的交给搭一下。" />

      <div className={composer}>
        <MarkdownInputField
          value={prompt}
          onChange={setPrompt}
          placeholder="例如：做一个社区宠物医院的预约小程序，能选医生和时间段"
          triggerSendKey="Enter"
          maxHeight={180}
          attachment={{ enable: false }}
          suggestionProps={{ enabled: false }}
          toolsRender={() => [
            <ButtonTabGroup
              key="app-type"
              items={APP_TYPE_ITEMS}
              activeKey={appType}
              onChange={setAppType}
            />,
          ]}
          onSend={handleSend}
        />
      </div>
    </div>
  )
}
