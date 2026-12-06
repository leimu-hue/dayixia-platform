/**
 * 通用出入参类型：与具体业务模块无关、被多个模块共用的结构。
 */

/** 统一响应结构（code 为 0 时 data 即业务数据） */
export interface ApiResponse<T> {
  code: number
  msg: string
  data: T
}
