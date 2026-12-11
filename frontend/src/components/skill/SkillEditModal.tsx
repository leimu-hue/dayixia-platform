import { Alert, App } from 'antd'
import { ModalForm, ProFormDigit, ProFormTextArea } from '@ant-design/pro-components'
import { useState } from 'react'
import { apiErrorMessage } from '@/api/client'
import { updateSkill } from '@/api/skill'
import type { Skill } from '@/api/types/skill'
import { trimText } from '@/components/common/formValues'

interface SkillFormValues {
  description: string
  whenToUse: string
  sort: number
}

interface SkillEditModalProps {
  skill: Skill
  onClose: () => void
  /** 保存成功：调用方负责关闭弹窗并刷新列表与详情 */
  onSaved: () => void
}

/** 编辑技能元数据：名称、正文、资源与来源只读，只能通过重新导入更新 */
export default function SkillEditModal({ skill, onClose, onSaved }: SkillEditModalProps) {
  const [submitting, setSubmitting] = useState(false)
  const { message } = App.useApp()

  const handleFinish = async (values: SkillFormValues) => {
    setSubmitting(true)
    try {
      await updateSkill(skill.id, {
        description: trimText(values.description),
        whenToUse: trimText(values.whenToUse),
        sort: values.sort ?? 0,
      })
      message.success('技能元数据已更新')
      onSaved()
      return true
    } catch (error) {
      message.error(apiErrorMessage(error))
      return false
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <ModalForm<SkillFormValues>
      open
      title="编辑技能"
      width={560}
      layout="vertical"
      initialValues={{
        description: skill.description,
        whenToUse: skill.whenToUse,
        sort: skill.sort,
      }}
      modalProps={{
        okText: '保存',
        cancelText: '取消',
        mask: { closable: false },
        onCancel: onClose,
      }}
      submitter={{ submitButtonProps: { loading: submitting } }}
      onFinish={handleFinish}
      onOpenChange={(open) => {
        if (!open) onClose()
      }}
    >
      <Alert
        type="info"
        showIcon
        style={{ marginBottom: 16 }}
        title={`${skill.name} · rev ${skill.revision}`}
        description="正文与资源只能通过重新导入更新；名称创建后不可修改。"
      />
      <ProFormTextArea
        name="description"
        label="描述"
        placeholder="说明技能解决什么问题"
        fieldProps={{ maxLength: 1024, showCount: true, autoSize: { minRows: 3, maxRows: 6 } }}
        extra="1–1024 字符；进入模型目录时会按 500 字符截断。"
        rules={[
          { required: true, message: '请输入描述' },
          { max: 1024, message: '描述不能超过 1024 个字符' },
        ]}
      />
      <ProFormTextArea
        name="whenToUse"
        label="使用提示"
        placeholder="说明何时应该使用这个技能"
        fieldProps={{ maxLength: 2048, showCount: true, autoSize: { minRows: 2, maxRows: 5 } }}
        extra="仅管理台展示，本期不进入模型目录。"
        rules={[{ max: 2048, message: '使用提示不能超过 2048 个字符' }]}
      />
      <ProFormDigit
        name="sort"
        label="排序值"
        min={0}
        max={9999}
        fieldProps={{ precision: 0, style: { width: '100%' } }}
        extra="0–9999，数值越小越靠前。"
        rules={[{ type: 'number', min: 0, max: 9999, message: '排序值范围 0–9999' }]}
      />
    </ModalForm>
  )
}
