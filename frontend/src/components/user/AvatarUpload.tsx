import { App, Avatar, Spin, theme, Upload } from 'antd'
import { useState } from 'react'
import { apiErrorMessage } from '@/api/client'
import { uploadAvatar } from '@/api/user'

/** 允许的头像图片类型（与后端 40002 校验口径一致） */
const ACCEPTED_TYPES = ['image/jpeg', 'image/png', 'image/webp']
const MAX_SIZE_BYTES = 2 * 1024 * 1024

interface AvatarUploadProps {
  /** 当前头像 URL，空串表示未设置 */
  value?: string
  /** 上传成功后回填新 URL；头像随资料保存后生效 */
  onChange?: (url: string) => void
}

/** 头像上传：前端先校验类型与大小，再上传并即时预览 */
export default function AvatarUpload({ value, onChange }: AvatarUploadProps) {
  const { token } = theme.useToken()
  const { message } = App.useApp()
  const [uploading, setUploading] = useState(false)

  return (
    <div style={{ display: 'flex', alignItems: 'center', gap: 16 }}>
      <Upload
        accept={ACCEPTED_TYPES.join(',')}
        showUploadList={false}
        beforeUpload={(file) => {
          if (!ACCEPTED_TYPES.includes(file.type)) {
            message.error('文件类型不支持，请选择 jpg、png 或 webp 图片')
            return Upload.LIST_IGNORE
          }
          if (file.size > MAX_SIZE_BYTES) {
            message.error('文件大小超过限制，请压缩到 2MB 以内')
            return Upload.LIST_IGNORE
          }
          return true
        }}
        customRequest={async (options) => {
          const file = options.file
          if (!(file instanceof File)) {
            message.error('文件读取失败，请重新选择')
            return
          }
          setUploading(true)
          try {
            const result = await uploadAvatar(file)
            onChange?.(result.url)
            options.onSuccess?.(result)
          } catch (error) {
            message.error(apiErrorMessage(error))
            if (error instanceof Error) options.onError?.(error)
          } finally {
            setUploading(false)
          }
        }}
      >
        <Spin spinning={uploading}>
          <Avatar
            src={value || undefined}
            size={88}
            style={{
              backgroundColor: token.colorPrimaryBg,
              color: token.colorPrimary,
              fontSize: 28,
              cursor: 'pointer',
            }}
          >
            搭
          </Avatar>
        </Spin>
      </Upload>
      <div style={{ color: 'var(--ant-color-text-secondary)', fontSize: 13, lineHeight: 1.7 }}>
        <div>点击头像上传新图片</div>
        <div>支持 jpg、png、webp，不超过 2MB</div>
      </div>
    </div>
  )
}
