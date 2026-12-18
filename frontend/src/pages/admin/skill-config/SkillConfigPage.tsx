import { lazy, Suspense } from 'react'
import { useLocation } from 'react-router'
import PageLoading from '@/components/common/feedback/PageLoading'
import SkillListPage from '@/pages/admin/skill-config/SkillListPage'

const SkillVersionDetailPage = lazy(
  () => import('@/pages/admin/skill-config/SkillVersionDetailPage'),
)
const SkillVersionsPage = lazy(() => import('@/pages/admin/skill-config/SkillVersionsPage'))
const SkillVersionComparePage = lazy(
  () => import('@/pages/admin/skill-config/SkillVersionComparePage'),
)
const SkillEditPage = lazy(() => import('@/pages/admin/skill-config/SkillEditPage'))

/** 把技能路由的子页面保留在同一 ProLayout 外壳中 */
export default function SkillConfigPage() {
  const { pathname } = useLocation()
  const compareMatch = pathname.match(/^\/admin\/skills\/(\d+)\/versions\/(\d+)\/compare$/)
  const versionMatch = pathname.match(/^\/admin\/skills\/(\d+)\/versions\/(\d+)$/)
  const versionsMatch = pathname.match(/^\/admin\/skills\/(\d+)\/versions$/)
  const editMatch = pathname.match(/^\/admin\/skills\/(\d+)\/edit$/)
  const detailMatch = pathname.match(/^\/admin\/skills\/(\d+)$/)

  let content = <SkillListPage />
  if (compareMatch) {
    content = (
      <SkillVersionComparePage skillId={Number(compareMatch[1])} versionId={Number(compareMatch[2])} />
    )
  } else if (versionMatch) {
    content = (
      <SkillVersionDetailPage skillId={Number(versionMatch[1])} versionId={Number(versionMatch[2])} />
    )
  } else if (versionsMatch) {
    content = <SkillVersionsPage skillId={Number(versionsMatch[1])} />
  } else if (editMatch) {
    content = <SkillEditPage skillId={Number(editMatch[1])} />
  } else if (detailMatch) {
    content = <SkillVersionDetailPage skillId={Number(detailMatch[1])} />
  }

  return <Suspense fallback={<PageLoading />}>{content}</Suspense>
}
