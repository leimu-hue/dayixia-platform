import { LoadingOutlined } from '@ant-design/icons'
import { Tag } from 'antd'
import { InitStatus } from '@/api/types/project'
import { INIT_STATUS_COLORS, INIT_STATUS_LABELS } from '@/components/project/constants'

interface ProjectStatusTagProps {
  status: InitStatus
}

/** 项目初始内容状态标签：导入中带转圈图标，其余用语义色区分 */
export default function ProjectStatusTag({ status }: ProjectStatusTagProps) {
  return (
    <Tag color={INIT_STATUS_COLORS[status]} icon={status === InitStatus.Importing ? <LoadingOutlined spin /> : undefined}>
      {INIT_STATUS_LABELS[status]}
    </Tag>
  )
}
