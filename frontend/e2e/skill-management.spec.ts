import { expect, test, type Locator, type Page } from '@playwright/test'

/**
 * 技能管理端到端用例：真实后端 + 真实前端，覆盖「导入 → 查看 → 编辑 → 启停 → 删除」主链路。
 *
 * <p>技能名带随机后缀：同一库重复执行不触发 40906 名称冲突，也不依赖上一条用例的残留数据。
 */

const SKILL_PREFIX = 'e2e-skill'
const ACCOUNT = 'admin01'
const PASSWORD = 'admin123456'

function buildSkillMarkdown(name: string, description: string): string {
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
    'E2E 正文内容。',
    '',
  ].join('\n')
}

/** antd 会在恰好两个汉字的按钮文本中插入空格（「登 录」），匹配时允许空白 */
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

/** 打开导入弹窗、选中一个 SKILL.md 并提交；返回弹窗供断言结果 */
async function submitSkillPackage(
  page: Page,
  name: string,
  description: string,
): Promise<Locator> {
  await page.getByRole('button', { name: '导入技能' }).click()
  const dialog = page.getByRole('dialog', { name: '导入技能' })
  await expect(dialog).toBeVisible()
  await dialog.locator('input[type="file"]').setInputFiles({
    name: 'SKILL.md',
    mimeType: 'text/markdown',
    buffer: Buffer.from(buildSkillMarkdown(name, description)),
  })
  await dialog.getByRole('button', { name: '开始导入' }).click()
  return dialog
}

test.describe('技能管理', () => {
  test('导入 → 详情 → 编辑 → 停用 → 启用 → 删除', async ({ page }) => {
    const name = `${SKILL_PREFIX}-${Date.now().toString(36)}`
    await openSkillPage(page)

    // 导入：单选 SKILL.md 走上传通道，单文件技能不需要包内子路径
    const importDialog = await submitSkillPackage(page, name, 'E2E 导入的技能')
    await expect(importDialog.getByText(`技能「${name}」已写入平台`)).toBeVisible()
    await importDialog.getByRole('button', { name: buttonName('完成') }).click()

    const row = page.getByRole('row').filter({ hasText: name }).first()
    await expect(row).toBeVisible()
    await expect(row.getByText('本地上传')).toBeVisible()
    await expect(row.getByText('启用', { exact: true })).toBeVisible()
    // 上传来源不能重新同步，与后端 42212 语义一致
    await expect(row.getByRole('button', { name: buttonName('同步') })).toHaveCount(0)

    // 详情：默认展示指令正文与元数据，关闭后回到列表
    await row.getByRole('button', { name: buttonName('详情') }).click()
    const drawer = page.getByRole('dialog').filter({ hasText: name }).first()
    await expect(drawer.getByText('E2E 正文内容。').first()).toBeVisible()
    await drawer.getByRole('tab', { name: '元数据' }).click()
    await expect(drawer.getByText('author').first()).toBeVisible()
    await drawer.getByRole('button', { name: buttonName('关闭') }).click()
    await expect(drawer).toBeHidden()

    // 编辑：只改描述，列表按新描述渲染
    await row.getByRole('button', { name: buttonName('编辑') }).click()
    const editDialog = page.getByRole('dialog', { name: '编辑技能' })
    await editDialog.getByLabel('描述').fill('E2E 编辑后的描述')
    await editDialog.getByRole('button', { name: buttonName('保存') }).click()
    await expect(editDialog).toBeHidden()
    await expect(page.getByRole('row').filter({ hasText: name }).first()).toContainText(
      'E2E 编辑后的描述',
    )

    // 停用：需要二次确认，确认后列表状态变为停用
    await page.getByLabel(`切换技能「${name}」状态`).first().click()
    const disableDialog = page.getByRole('dialog', { name: '停用技能？' })
    await expect(disableDialog).toBeVisible()
    await disableDialog.getByRole('button', { name: buttonName('停用') }).click()
    await expect(disableDialog).toBeHidden()
    await expect(
      page.getByRole('row').filter({ hasText: name }).first().getByText('停用', { exact: true }),
    ).toBeVisible()

    // 启用：无需确认，直接提交
    await page.getByLabel(`切换技能「${name}」状态`).first().click()
    await expect(
      page.getByRole('row').filter({ hasText: name }).first().getByText('启用', { exact: true }),
    ).toBeVisible()

    // 删除：逻辑删除，列表回到空态
    await page
      .getByRole('row')
      .filter({ hasText: name })
      .first()
      .getByRole('button', { name: buttonName('删除') })
      .click()
    const deleteDialog = page.getByRole('dialog', { name: '删除技能？' })
    await expect(deleteDialog).toBeVisible()
    await deleteDialog.getByRole('button', { name: buttonName('删除') }).click()
    await expect(deleteDialog).toBeHidden()
    await expect(page.getByRole('row').filter({ hasText: name })).toHaveCount(0)
  })

  test('导入表单：未选文件与非法远程地址在前端被拦截', async ({ page }) => {
    const name = `${SKILL_PREFIX}-${Date.now().toString(36)}`
    await openSkillPage(page)

    await page.getByRole('button', { name: '导入技能' }).click()
    const dialog = page.getByRole('dialog', { name: '导入技能' })

    // 未选文件：本地校验直接提示，不发请求
    await dialog.getByRole('button', { name: '开始导入' }).click()
    await expect(dialog.getByText('请先选择一个 .zip / .md / .markdown 文件')).toBeVisible()

    // 远程地址：非 https 由表单规则拦截
    await dialog.getByRole('tab', { name: '远程地址' }).click()
    await dialog.getByPlaceholder('https://github.com/owner/repo/tree/main/skills/foo').fill(`ftp://example.com/${name}`)
    await dialog.getByRole('button', { name: '开始导入' }).click()
    await expect(dialog.getByText('只支持 https:// 地址')).toBeVisible()
  })

  test('同名技能：默认冲突，勾选覆盖后导入成功', async ({ page }) => {
    const name = `${SKILL_PREFIX}-${Date.now().toString(36)}`
    await openSkillPage(page)

    const first = await submitSkillPackage(page, name, '第一版描述')
    await expect(first.getByText(`技能「${name}」已写入平台`)).toBeVisible()
    await first.getByRole('button', { name: buttonName('完成') }).click()

    // 未勾选覆盖：后端 40906，前端补一句可操作提示
    const conflict = await submitSkillPackage(page, name, '第二版描述')
    await expect(conflict.getByText(/覆盖同名技能」后重试/)).toBeVisible()

    // 勾选覆盖后重试：勾选状态必须能进到表单，否则 overwrite 恒为 false
    await conflict.getByRole('checkbox').check()
    await conflict.getByRole('button', { name: '开始导入' }).click()
    await expect(conflict.getByText('已覆盖同名技能')).toBeVisible()
    await conflict.getByRole('button', { name: buttonName('完成') }).click()
    await expect(
      page.getByRole('row').filter({ hasText: name }).first(),
    ).toContainText('第二版描述')
  })
})
