import { ProForm, ProFormText, type ProFormRef } from '@ant-design/pro-components'
import { App, Button } from 'antd'
import { useEffect, useRef, useState } from 'react'
import { useNavigate, useSearchParams } from 'react-router'
import { apiErrorMessage, ApiError, takeLoginNotice } from '@/api/errors'
import {
  isPasswordConfirmed,
  PASSWORD_MISMATCH_MESSAGE,
  PASSWORD_PATTERN,
  PASSWORD_RULE_MESSAGE,
} from '@/components/common/form/validation'
import ThemeSwitcher from '@/components/common/theme/ThemeSwitcher'
import { useAuth } from '@/context/AuthContext'
import { loginLandingPath } from '@/router/navigation'
import styles from '@/pages/auth/LoginPage.module.css'

type Mode = 'login' | 'register'

interface AuthFormValues {
  account: string
  username: string
  email: string
  password: string
  confirm: string
}

export default function LoginPage() {
  const {
    page,
    glow,
    themeControl,
    panel,
    brand,
    brandMark,
    brandName,
    title,
    switchLine,
    switchButton,
  } = styles
  const [mode, setMode] = useState<Mode>('login')
  const formRef = useRef<ProFormRef<AuthFormValues> | undefined>(undefined)
  const { login, register } = useAuth()
  const navigate = useNavigate()
  const [searchParams] = useSearchParams()
  const { message } = App.useApp()

  // 登录态过期等跳转过来时，一次性展示原因
  useEffect(() => {
    const notice = takeLoginNotice()
    if (notice) message.warning(notice)
  }, [message])

  const switchMode = (next: Mode) => {
    formRef.current?.resetFields()
    setMode(next)
  }

  const handleSubmit = async (values: AuthFormValues) => {
    try {
      if (mode === 'register') {
        await register(values.username.trim(), values.email.trim(), values.password)
        message.success('注册成功，请等待管理员审核后登录')
        switchMode('login')
        return true
      }
      const currentUser = await login(values.account.trim(), values.password)
      // 管理员默认落到管理后台；试聊统一从渠道管理入口在新标签页进入项目工作台
      navigate(loginLandingPath(currentUser.role, searchParams.get('redirect')), { replace: true })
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
    <div className={page}>
      {/* 背后一层极淡的渐变光晕，呼应品牌渐变 */}
      <div className={glow} aria-hidden />
      <div className={themeControl}>
        <ThemeSwitcher />
      </div>
      <div className={panel}>
        <div className={brand}>
          <div className={brandMark} aria-hidden>
            搭
          </div>
          <div className={brandName}>搭一下</div>
        </div>

        <h1 className={title}>{mode === 'login' ? '登录' : '创建账号'}</h1>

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
                  { pattern: PASSWORD_PATTERN, message: PASSWORD_RULE_MESSAGE },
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
                      const password = formRef.current?.getFieldValue('password') as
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
            </>
          )}
        </ProForm>

        <div className={switchLine}>
          {mode === 'login' ? '还没有账号？' : '已有账号？'}
          <Button
            type="link"
            className={switchButton ?? ''}
            onClick={() => switchMode(mode === 'login' ? 'register' : 'login')}
          >
            {mode === 'login' ? '立即注册' : '返回登录'}
          </Button>
        </div>
      </div>
    </div>
  )
}
