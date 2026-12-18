/**
 * 通用表单取值辅助，供各业务表单共用。
 *
 * 仓库的目录分层固定为 api / context / router / pages / components，没有单独的 utils 层，
 * 与业务无关的通用函数按功能放在 components/common 对应子目录下，和通用组件一起维护。
 */

/**
 * 取文本字段并去掉首尾空白；缺席时返回空串。
 *
 * ProForm 提交时，未触碰且初始值为空串的文本字段可能缺席（值为 undefined），
 * 业务层一律按空串处理，避免在提交路径上抛异常。
 */
export function trimText(value: string | undefined): string {
  return (value ?? '').trim()
}
