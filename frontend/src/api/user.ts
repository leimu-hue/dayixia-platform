import { request } from '@/api/client'
import type { UpdateProfilePayload, UploadAvatarResult, UserInfo } from '@/api/types/user'

/** 修改个人资料（2.5）：昵称与头像，返回更新后的用户信息 */
export function updateProfile(payload: UpdateProfilePayload): Promise<UserInfo> {
  return request<UserInfo>('/user/me', {
    method: 'PUT',
    body: JSON.stringify(payload),
  })
}

/** 修改密码（2.6） */
export function changePassword(oldPassword: string, newPassword: string): Promise<null> {
  return request<null>('/user/password', {
    method: 'PUT',
    body: JSON.stringify({ oldPassword, newPassword }),
  })
}

/** 上传头像（2.9）：jpg/png/webp，不超过 2MB，返回访问 URL */
export function uploadAvatar(file: File): Promise<UploadAvatarResult> {
  const form = new FormData()
  form.append('file', file)
  return request<UploadAvatarResult>('/user/avatar', { method: 'POST', body: form })
}
