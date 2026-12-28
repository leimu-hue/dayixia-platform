/**
 * 平台消息出入参类型，字段严格对应 docs/apis/平台消息.md。
 */

/** 消息渠道，对齐后端 MessageChannel */
export const MessageChannel = {
  Platform: 'PLATFORM',
  Email: 'EMAIL',
} as const

export type MessageChannel = (typeof MessageChannel)[keyof typeof MessageChannel]

/** 消息业务类型，对齐后端 MessageBizType */
export const MessageBizType = {
  UserReviewPending: 'USER_REVIEW_PENDING',
  UserApproved: 'USER_APPROVED',
} as const

export type MessageBizType = (typeof MessageBizType)[keyof typeof MessageBizType]

/** 平台消息项 */
export interface MessageItem {
  id: number
  channel: MessageChannel
  bizType: MessageBizType
  /** 业务关联用户 ID：待审核通知为被审核用户 ID；审核通过通知为收件用户本人 ID */
  bizId: number
  title: string
  content: string
  read: boolean
  createTime: string
}

/** 平台消息分页返回 */
export interface MessagePageResult {
  total: number
  page: number
  size: number
  list: MessageItem[]
}
