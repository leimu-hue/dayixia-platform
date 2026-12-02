import { ProLayout } from '@ant-design/pro-components'
import { ConfigProvider } from 'antd'
import zhCN from 'antd/locale/zh_CN'

/** 占位首页：ProLayout 外壳，页面功能在后续章节实现 */
export default function App() {
  return (
    <ConfigProvider locale={zhCN}>
      <ProLayout
        title="搭一下"
        logo={false}
        layout="side"
        fixSiderbar
        siderWidth={220}
        route={{
          path: '/',
          routes: [
            { path: '/', name: '首页' },
            { path: '/workspace', name: '应用工作台' },
          ],
        }}
      >
        <div style={{ padding: 24 }}>
          <h2>搭一下</h2>
          <p>项目初始化完成，页面内容待开发。</p>
        </div>
      </ProLayout>
    </ConfigProvider>
  )
}
