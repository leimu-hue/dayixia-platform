import { ProForm, ProFormText, type ProFormRef } from '@ant-design/pro-components'
import { App, Card } from 'antd'
import { useRef, useState } from 'react'
import { useNavigate } from 'react-router'
import { apiErrorMessage, ApiError } from '@/api/errors'
import {
  isPasswordConfirmed,
  PASSWORD_MISMATCH_MESSAGE,
  PASSWORD_PATTERN,
  PASSWORD_RULE_MESSAGE,
} from '@/components/common/form/validation'
import AvatarUpload from '@/components/user/AvatarUpload'
import { useAuth } from '@/context/AuthContext'
import { changePassword, updateProfile } from '@/api/user'

interface ProfileFormValues {
  nickname: string
}

interface PasswordFormValues {
  oldPassword: string
  newPassword: string
  confirm: string
}

const cardStyle = { maxWidth: 720 }

export default function ProfilePage() {
  const { user, applyUser, logout } = useAuth()
  const navigate = useNavigate()
  const [avatarUrl, setAvatarUrl] = useState(user?.avatar ?? '')
  const passwordFormRef = useRef<ProFormRef<PasswordFormValues> | undefined>(undefined)
  const { message, modal } = App.useApp()

  if (!user) return null

  const handleUpdateProfile = async (values: ProfileFormValues) => {
    try {
      const updated = await updateProfile({ nickname: values.nickname.trim(), avatar: avatarUrl })
      applyUser(updated)
      message.success('资料已更新')
      return true
    } catch (error) {
      message.error(apiErrorMessage(error))
      return false
    }
  }

  const handleChangePassword = async (values: PasswordFormValues) => {
    try {
      await changePassword(values.oldPassword, values.newPassword)
      passwordFormRef.current?.resetFields()
      modal.confirm({
        title: '密码修改成功',
        content: '为了账号安全，请使用新密码重新登录。',
        okText: '重新登录',
        cancelText: '稍后再说',
        onOk: async () => {
          await logout()
          navigate('/login')
        },
      })
      return true
    } catch (error) {
      // 42201-原密码错误：定位到原密码字段
      if (error instanceof ApiError && error.code === 42201) {
        passwordFormRef.current?.setFields([{ name: 'oldPassword', errors: [error.message] }])
      } else {
        message.error(apiErrorMessage(error))
      }
      return false
    }
  }

  return (
    // 外壳内容区不留白，页面自己决定内边距
    <div
      style={{
        display: 'flex',
        flexDirection: 'column',
        gap: 16,
        width: '100%',
        maxWidth: 768,
        margin: '0 auto',
        padding: '24px 24px 32px',
      }}
    >
      <Card title="基本资料" style={cardStyle}>
        <div style={{ marginBottom: 24 }}>
          <div style={{ marginBottom: 8 }}>头像</div>
          <AvatarUpload value={avatarUrl} onChange={setAvatarUrl} />
        </div>
        <ProForm<ProfileFormValues>
          layout="vertical"
          initialValues={{ nickname: user.nickname }}
          onFinish={handleUpdateProfile}
          submitter={{
            searchConfig: { submitText: '保存资料' },
            resetButtonProps: false,
          }}
        >
          <ProFormText
            name="nickname"
            label="昵称"
            placeholder="1–32 个字符"
            fieldProps={{ autoComplete: 'nickname' }}
            rules={[
              { required: true, whitespace: true, message: '请输入昵称' },
              { max: 32, message: '昵称不能超过 32 个字符' },
            ]}
          />
        </ProForm>
      </Card>

      <Card title="修改密码" style={cardStyle}>
        <ProForm<PasswordFormValues>
          formRef={passwordFormRef}
          layout="vertical"
          onFinish={handleChangePassword}
          submitter={{
            searchConfig: { submitText: '修改密码' },
            resetButtonProps: false,
          }}
        >
          <ProFormText.Password
            name="oldPassword"
            label="原密码"
            placeholder="请输入原密码"
                fieldProps={{ autoComplete: 'current-password' }}
            rules={[{ required: true, message: '请输入原密码' }]}
          />
          <ProFormText.Password
            name="newPassword"
            label="新密码"
            placeholder="8–64 位，需同时包含字母与数字"
                fieldProps={{ autoComplete: 'new-password' }}
            rules={[
              { required: true, message: '请输入新密码' },
              { pattern: PASSWORD_PATTERN, message: PASSWORD_RULE_MESSAGE },
            ]}
          />
          <ProFormText.Password
            name="confirm"
            label="确认新密码"
            placeholder="请再次输入新密码"
                fieldProps={{ autoComplete: 'new-password' }}
            rules={[
              { required: true, message: '请再次输入新密码' },
              {
                validator: (_, value) => {
                  const password = passwordFormRef.current?.getFieldValue('newPassword') as
                    | string
                    | undefined
                  if (isPasswordConfirmed(password, value as string | undefined)) {
                    return Promise.resolve()
                  }
                  return Promise.reject(new Error(PASSWORD_MISMATCH_MESSAGE))
                },
              },
            ]}
          />
        </ProForm>
      </Card>
    </div>
  )
}
