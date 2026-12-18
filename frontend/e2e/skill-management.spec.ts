import { expect, test, type Locator, type Page } from '@playwright/test'

/** 技能管理主链路：导入暂存批次 → 检查 edit → 发布 → 启停 → 删除。 */

const SKILL_PREFIX = 'e2e-skill'
const ACCOUNT = 'admin01'
const PASSWORD = 'admin123456'
const DEFAULT_BODY = 'E2E 正文内容。'

function buildSkillMarkdown(name: string, description: string, body: string): string {
  return [
    '---',
    `name: ${name}`,
    `description: ${description}`,
    'metadata:',
    '  author: e2e',
    '---',
    '',
    `# ${name}`,
    '',
    body,
    '',
  ].join('\n')
}

/** antd 可能在短中文按钮文本中插入空格，匹配时忽略间隔空白 */
function buttonName(label: string): RegExp {
  return new RegExp(`^${[...label].join('\\s*')}$`)
}

async function login(page: Page): Promise<void> {
  await page.goto('/login')
  await page.getByPlaceholder('请输入用户名或邮箱').fill(ACCOUNT)
  await page.getByPlaceholder('请输入密码').fill(PASSWORD)
  await page.getByRole('button', { name: buttonName('登录') }).click()
  await expect(page).not.toHaveURL(/\/login/)
}

async function openSkillPage(page: Page): Promise<void> {
  await login(page)
  await page.getByRole('link', { name: '技能管理' }).click()
  await expect(page).toHaveURL(/\/admin\/skills/)
  await expect(page.getByRole('heading', { name: '技能管理' })).toBeVisible()
}

async function prepareSkillPackage(
  page: Page,
  name: string,
  description: string,
  body = DEFAULT_BODY,
): Promise<Locator> {
  await page.getByRole('button', { name: '导入技能' }).click()
  const dialog = page.getByRole('dialog', { name: '导入技能' })
  await expect(dialog).toBeVisible()
  await dialog.locator('input[type="file"]').setInputFiles({
    name: 'SKILL.md',
    mimeType: 'text/markdown',
    buffer: Buffer.from(buildSkillMarkdown(name, description, body)),
  })
  await dialog.getByRole('button', { name: '开始准备' }).click()
  await expect(dialog.getByRole('button', { name: /提交 1 项/ })).toBeVisible()
  return dialog
}

async function submitSkillPackage(
  page: Page,
  name: string,
  description: string,
  body = DEFAULT_BODY,
): Promise<Locator> {
  const dialog = await prepareSkillPackage(page, name, description, body)
  await dialog.getByRole('button', { name: /提交 1 项/ }).click()
  await expect(dialog.getByText('已写入 1 个技能')).toBeVisible()
  return dialog
}

async function searchSkills(page: Page, keyword: string): Promise<void> {
  await page.getByPlaceholder('技能名称或描述').fill(keyword)
  await page.getByRole('button', { name: buttonName('查询') }).click()
}

async function findSkillRow(page: Page, name: string): Promise<Locator> {
  await searchSkills(page, name)
  const row = page.getByRole('row').filter({ hasText: name }).first()
  await expect(row).toBeVisible()
  return row
}

test.describe('技能管理', () => {
  test('导入 → 查看 edit → 发布 → 停用 → 启用 → 删除', async ({ page }) => {
    const name = `${SKILL_PREFIX}-${Date.now().toString(36)}`
    await openSkillPage(page)

    const importDialog = await submitSkillPackage(page, name, 'E2E 导入的技能')
    await importDialog.getByRole('button', { name: buttonName('完成') }).click()
    await expect(importDialog).toBeHidden()

    const row = await findSkillRow(page, name)
    await expect(row.getByText('本地上传', { exact: true })).toBeVisible()
    await expect(row.getByText('未发布', { exact: true })).toBeVisible()
    await expect(row.getByText('edit 编辑中', { exact: true })).toBeVisible()

    // 新导入技能先是 edit 草稿，不会进入目录；详情展示版本正文与来源元数据
    await row.getByRole('button', { name: buttonName('详情') }).click()
    await expect(page).toHaveURL(/\/admin\/skills\/\d+\/versions\/\d+$/)
    await expect(page.getByText(DEFAULT_BODY).first()).toBeVisible()
    await page.getByRole('tab', { name: '元数据' }).click()
    await expect(page.getByText('author').first()).toBeVisible()

    // 发布 edit 后生成 v1
    await page.getByRole('button', { name: buttonName('发布') }).click()
    const publishDialog = page.getByRole('dialog', { name: '发布编辑版本 edit' })
    await expect(publishDialog).toBeVisible()
    await publishDialog.getByRole('button', { name: buttonName('确认发布') }).click()
    await expect(publishDialog).toBeHidden()

    // 回目录确认发布结果，再从目录进入详情查看当前版本与状态
    await page.goto('/admin/skills')
    const publishedRow = await findSkillRow(page, name)
    await expect(publishedRow.getByText('v1', { exact: true })).toBeVisible()
    await expect(publishedRow.getByText('已启用', { exact: true })).toBeVisible()
    await expect(publishedRow).toContainText('E2E 导入的技能')

    await publishedRow.getByRole('button', { name: buttonName('详情') }).click()
    await expect(page).toHaveURL(/\/admin\/skills\/\d+\/versions\/\d+$/)
    await expect(page.getByText('当前版本 · v1', { exact: true })).toBeVisible()

    // 停用需二次确认，启用直接执行
    await page.getByRole('button', { name: buttonName('停用') }).click()
    const disableDialog = page.getByRole('dialog', { name: '停用技能？' })
    await expect(disableDialog).toBeVisible()
    await disableDialog.getByRole('button', { name: buttonName('停用') }).click()
    await expect(disableDialog).toBeHidden()
    await expect(page.getByText('已停用', { exact: true })).toBeVisible()

    await page.getByRole('button', { name: buttonName('启用') }).click()
    await expect(page.getByText('已启用', { exact: true })).toBeVisible()

    // 删除后返回目录，技能及其版本不再可见
    await page.getByRole('button', { name: buttonName('删除') }).click()
    const deleteDialog = page.getByRole('dialog', { name: '删除技能？' })
    await expect(deleteDialog).toBeVisible()
    await deleteDialog.getByRole('button', { name: buttonName('删除') }).click()
    await expect(page).toHaveURL(/\/admin\/skills$/)

    await searchSkills(page, name)
    await expect(page.getByText(/没有符合条件的技能/)).toBeVisible()
    await expect(page.getByRole('row').filter({ hasText: name })).toHaveCount(0)
  })

  test('导入表单：未选文件与非法远程地址在前端被拦截', async ({ page }) => {
    await openSkillPage(page)

    await page.getByRole('button', { name: '导入技能' }).click()
    const dialog = page.getByRole('dialog', { name: '导入技能' })
    await dialog.getByRole('button', { name: '开始准备' }).click()
    await expect(dialog.getByText('请先选择一个 .zip / .md / .markdown 文件')).toBeVisible()

    await dialog.getByRole('tab', { name: '远程地址' }).click()
    await dialog
      .getByPlaceholder('https://github.com/owner/repo/tree/main/skills')
      .fill('ftp://example.com/invalid')
    await dialog.getByRole('button', { name: '开始准备' }).click()
    await expect(dialog.getByText('只支持 https:// 地址')).toBeVisible()
  })

  test('同名技能默认冲突，开启覆盖后只重试失败项', async ({ page }) => {
    const name = `${SKILL_PREFIX}-${Date.now().toString(36)}`
    await openSkillPage(page)

    const first = await submitSkillPackage(page, name, '第一版描述')
    await first.getByRole('button', { name: buttonName('完成') }).click()
    await expect(first).toBeHidden()

    // 正文也变化，确保技能包摘要不同，覆盖重试才会真正更新 edit 草稿
    const conflict = await prepareSkillPackage(page, name, '第二版描述', 'E2E 第二版正文内容。')
    await conflict.getByRole('button', { name: /提交 1 项/ }).click()
    await expect(conflict.getByText('同名冲突', { exact: true })).toBeVisible()

    await conflict.getByRole('switch').click()
    await conflict.getByRole('button', { name: '只重试失败项（1）' }).click()
    await expect(conflict.getByText('已覆盖', { exact: true })).toBeVisible()
    await conflict.getByRole('button', { name: buttonName('完成') }).click()
    await expect(conflict).toBeHidden()

    const row = await findSkillRow(page, name)
    await expect(row.getByText('未发布', { exact: true })).toBeVisible()
    await expect(row.getByText('edit 编辑中', { exact: true })).toBeVisible()

    // 覆盖只更新 edit 草稿，描述与正文在 edit 版本详情中核对
    await row.getByRole('button', { name: buttonName('详情') }).click()
    await expect(page).toHaveURL(/\/admin\/skills\/\d+\/versions\/\d+$/)
    await expect(page.getByText('E2E 第二版正文内容。').first()).toBeVisible()
    await page.getByRole('tab', { name: '元数据' }).click()
    await expect(page.getByText('第二版描述').first()).toBeVisible()
  })
})
