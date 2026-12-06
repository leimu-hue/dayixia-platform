import { ProForm, ProFormText, type ProFormRef } from '@ant-design/pro-components'
import { Button, message } from 'antd'
import { useEffect, useRef, useState } from 'react'
import { useNavigate, useSearchParams } from 'react-router'
import { apiErrorMessage, ApiError, takeLoginNotice } from '../../api/client'
import { useAuth } from '../../context/AuthContext'

type Mode = 'login' | 'register'

interface AuthFormValues {
  account: string
  username: string
  email: string
  password: string
  confirm: string
}

/** 仅接受站内路径（以 / 开头且非 //），防开放重定向 */
function safeRedirect(raw: string | null): string {
  if (raw?.startsWith('/') && !raw.startsWith('//')) return raw
  return '/'
}

const inkColor = '#1F2330'
const mutedColor = '#5A6072'

export default function LoginPage() {
  const [mode, setMode] = useState<Mode>('login')
  const formRef = useRef<ProFormRef<AuthFormValues> | undefined>(undefined)
  const { login, register } = useAuth()
  const navigate = useNavigate()
  const [searchParams] = useSearchParams()

  // 登录态过期等跳转过来时，一次性展示原因
  useEffect(() => {
    const notice = takeLoginNotice()
    if (notice) message.warning(notice)
  }, [])

  const switchMode = (next: Mode) => {
    formRef.current?.resetFields()
    setMode(next)
  }

  const handleSubmit = async (values: AuthFormValues) => {
    try {
      if (mode === 'login') {
        await login(values.account.trim(), values.password)
      } else {
        await register(values.username.trim(), values.email.trim(), values.password)
      }
      navigate(safeRedirect(searchParams.get('redirect')), { replace: true })
      return true
    } catch (error) {
      // 40901-用户名已存在 / 40902-邮箱已存在：定位到对应字段，其余直接展示后端文案
      if (error instanceof ApiError && error.code === 40901) {
        formRef.current?.setFields([{ name: 'username', errors: [error.message] }])
      } else if (error instanceof ApiError && error.code === 40902) {
        formRef.current?.setFields([{ name: 'email', errors: [error.message] }])
      } else {
        message.error(apiErrorMessage(error))
      }
      return false
    }
  }

  return (
    <div
      style={{
        minHeight: '100dvh',
        position: 'relative',
        display: 'flex',
        alignItems: 'center',
        justifyContent: 'center',
        padding: 24,
        background: '#F4F6FB',
      }}
    >
      {/* 背后一层极淡的渐变光晕，呼应品牌渐变 */}
      <div
        aria-hidden
        style={{
          position: 'absolute',
          inset: 0,
          pointerEvents: 'none',
          background:
            'radial-gradient(720px 380px at 18% -10%, rgba(46, 91, 255, 0.16), transparent 62%),' +
            'radial-gradient(560px 320px at 92% 112%, rgba(35, 196, 232, 0.14), transparent 62%)',
        }}
      />
      <div
        style={{
          position: 'relative',
          width: 400,
          maxWidth: '100%',
          minWidth: 0,
          boxSizing: 'border-box',
          background: '#FFFFFF',
          borderRadius: 20,
          boxShadow: '0 16px 48px rgba(31, 35, 48, 0.08), 0 2px 8px rgba(31, 35, 48, 0.04)',
          padding: '40px 40px 28px',
        }}
      >
        <div style={{ display: 'flex', alignItems: 'center', gap: 12 }}>
          <div
            aria-hidden
            style={{
              width: 44,
              height: 44,
              borderRadius: 12,
              flexShrink: 0,
              background: 'linear-gradient(135deg, #2E5BFF 0%, #23C4E8 100%)',
              color: '#FFFFFF',
              fontSize: 22,
              fontWeight: 600,
              display: 'flex',
              alignItems: 'center',
              justifyContent: 'center',
            }}
          >
            搭
          </div>
          <div style={{ fontSize: 26, fontWeight: 640, letterSpacing: '-0.5px', color: inkColor }}>
            搭一下
          </div>
        </div>

        <h1 style={{ margin: '28px 0 20px', fontSize: 20, fontWeight: 600, color: inkColor }}>
          {mode === 'login' ? '登录' : '创建账号'}
        </h1>

        <ProForm<AuthFormValues>
          key={mode}
          formRef={formRef}
          layout="vertical"
          onFinish={handleSubmit}
          submitter={{
            searchConfig: { submitText: mode === 'login' ? '登录' : '创建账号' },
            resetButtonProps: false,
            // ProForm 默认把按钮渲染成 type="button" 且只挂 onClick，表单里没有提交按钮时浏览器不会把
            // 输入框里的回车转成提交。改成原生 submit 后回车与点击走同一条路径，preventDefault 关掉
            // ProForm 自带的 form.submit()，避免一次提交发两次请求。
            submitButtonProps: { block: true, htmlType: 'submit', preventDefault: true },
          }}
        >
          {mode === 'login' ? (
            <>
              <ProFormText
                name="account"
                label="用户名或邮箱"
                placeholder="请输入用户名或邮箱"
                fieldProps={{ autoComplete: 'username', spellCheck: false }}
                rules={[{ required: true, message: '请输入用户名或邮箱' }]}
              />
              <ProFormText.Password
                name="password"
                label="密码"
                placeholder="请输入密码"
                fieldProps={{ autoComplete: 'current-password' }}
                rules={[{ required: true, message: '请输入密码' }]}
              />
            </>
          ) : (
            <>
              <ProFormText
                name="username"
                label="用户名"
                placeholder="3–32 位字母、数字或下划线"
                fieldProps={{ autoComplete: 'username', spellCheck: false }}
                rules={[
                  { required: true, message: '请输入用户名' },
                  { pattern: /^[A-Za-z0-9_]{3,32}$/, message: '用户名为 3–32 位字母、数字或下划线' },
                ]}
              />
              <ProFormText
                name="email"
                label="邮箱"
                placeholder="请输入邮箱"
                fieldProps={{ autoComplete: 'email', spellCheck: false }}
                rules={[
                  { required: true, message: '请输入邮箱' },
                  { type: 'email', message: '邮箱格式不正确' },
                  { max: 128, message: '邮箱不能超过 128 个字符' },
                ]}
              />
              <ProFormText.Password
                name="password"
                label="密码"
                placeholder="8–64 位，需同时包含字母与数字"
                fieldProps={{ autoComplete: 'new-password' }}
                rules={[
                  { required: true, message: '请输入密码' },
                  {
                    pattern: /^(?=.*[A-Za-z])(?=.*\d)[\S]{8,64}$/,
                    message: '密码为 8–64 位，需同时包含字母与数字',
                  },
                ]}
              />
              <ProFormText.Password
                name="confirm"
                label="确认密码"
                placeholder="请再次输入密码"
                fieldProps={{ autoComplete: 'new-password' }}
                rules={[
                  { required: true, message: '请再次输入密码' },
                  {
                    validator: (_, value) => {
                      if (!value || value === formRef.current?.getFieldValue('password')) {
                        return Promise.resolve()
                      }
                      return Promise.reject(new Error('两次输入的密码不一致'))
                    },
                  },
                ]}
              />
            </>
          )}
        </ProForm>

        <div style={{ marginTop: 20, textAlign: 'center', fontSize: 14, color: mutedColor }}>
          {mode === 'login' ? '还没有账号？' : '已有账号？'}
          <Button
            type="link"
            style={{ padding: '0 4px' }}
            onClick={() => switchMode(mode === 'login' ? 'register' : 'login')}
          >
            {mode === 'login' ? '立即注册' : '返回登录'}
          </Button>
        </div>
      </div>
    </div>
  )
}
