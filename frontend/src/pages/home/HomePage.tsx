import { Button, Card, Space } from 'antd'
import { useNavigate } from 'react-router'
import { useAuth } from '../../context/AuthContext'

/** 首页：登录后的落地页 */
export default function HomePage() {
  const { user } = useAuth()
  const navigate = useNavigate()

  const displayName = user ? user.nickname || user.username : ''

  return (
    <Card style={{ maxWidth: 720 }}>
      <h1 style={{ margin: 0, fontSize: 24, fontWeight: 600 }}>你好，{displayName}</h1>
      <p style={{ margin: '12px 0 24px', color: '#5A6072' }}>
        你已登录搭一下。可以完善个人资料，或从左侧菜单进入其他功能。
      </p>
      <Space>
        <Button type="primary" onClick={() => navigate('/profile')}>
          完善个人资料
        </Button>
        {user?.role === 'admin' && <Button onClick={() => navigate('/admin/users')}>用户管理</Button>}
      </Space>
    </Card>
  )
}
