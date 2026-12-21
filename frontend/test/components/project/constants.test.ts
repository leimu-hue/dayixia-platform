import { describe, expect, it } from 'vitest'
import { extensionOf } from '@/components/common/shared/format'
import {
  defaultProjectChannelId,
  FilePreviewKind,
  formatSize,
  githubRepoName,
  GITHUB_URL_PATTERN,
  isImagePath,
  quickProjectName,
  resolveFilePreview,
  trialProjectBaseName,
} from '@/components/project/constants'

describe('项目展示常量与格式化', () => {
  it('从 GitHub 地址末段派生默认项目名并去掉 .git', () => {
    expect(githubRepoName('https://github.com/owner/demo-repo')).toBe('demo-repo')
    expect(githubRepoName('https://github.com/owner/demo-repo.git/')).toBe('demo-repo')
    expect(githubRepoName('')).toBe('')
    expect(githubRepoName(`https://github.com/owner/${'a'.repeat(80)}`)).toHaveLength(64)
  })

  it('首页快捷创建项目名取提示词前 30 个字符且不拆坏 emoji', () => {
    expect(quickProjectName('  做一个记账工具  ')).toBe('做一个记账工具')
    expect(quickProjectName('啊'.repeat(40))).toHaveLength(30)
    expect(quickProjectName(`${'啊'.repeat(29)}😀😀`)).toBe(`${'啊'.repeat(29)}😀`)
  })

  it('GitHub 地址只接受 https://github.com/{owner}/{repo}', () => {
    expect(GITHUB_URL_PATTERN.test('https://github.com/owner/repo')).toBe(true)
    expect(GITHUB_URL_PATTERN.test('https://github.com/owner/repo/')).toBe(true)
    expect(GITHUB_URL_PATTERN.test('http://github.com/owner/repo')).toBe(false)
    expect(GITHUB_URL_PATTERN.test('https://github.com/owner')).toBe(false)
    expect(GITHUB_URL_PATTERN.test('https://github.com/owner/repo/tree/main')).toBe(false)
  })

  it('按扩展名白名单判定文本、图片与不支持预览', () => {
    expect(extensionOf('README.md')).toBe('md')
    expect(extensionOf('.env')).toBe('')
    expect(extensionOf('src/组件/logo.PNG')).toBe('png')
    expect(resolveFilePreview('README.md')).toBe(FilePreviewKind.Text)
    expect(resolveFilePreview('src/data.json')).toBe(FilePreviewKind.Text)
    expect(resolveFilePreview('assets/logo.png')).toBe(FilePreviewKind.Image)
    expect(resolveFilePreview('assets/logo.svg')).toBe(FilePreviewKind.Unsupported)
    expect(resolveFilePreview('archive.zip')).toBe(FilePreviewKind.Unsupported)
    expect(isImagePath('assets/logo.webp')).toBe(true)
    expect(isImagePath('assets/logo.svg')).toBe(false)
  })

  it('默认渠道优先取 isDefault，否则取首项，空列表返回 null', () => {
    expect(
      defaultProjectChannelId([
        { id: 2, channelType: 'QQ', accountKey: 'bot', displayName: 'QQ', isDefault: false },
        { id: 1, channelType: 'PLATFORM', accountKey: 'platform-default', displayName: '平台', isDefault: true },
      ]),
    ).toBe(1)
    expect(
      defaultProjectChannelId([
        { id: 2, channelType: 'QQ', accountKey: 'bot', displayName: 'QQ', isDefault: false },
      ]),
    ).toBe(2)
    expect(defaultProjectChannelId([])).toBeNull()
  })

  it('试聊项目名按码点截断且为序号预留空间，空名有兜底', () => {
    expect(trialProjectBaseName('QQ 机器人 10001')).toBe('试聊 · QQ 机器人 10001')
    expect(trialProjectBaseName('')).toBe('试聊 · 渠道账号')
    expect(trialProjectBaseName('   ')).toBe('试聊 · 渠道账号')
    const longName = trialProjectBaseName('啊'.repeat(128))
    expect(Array.from(longName).length).toBeLessThanOrEqual(61)
    const emojiName = trialProjectBaseName(`${'😀'.repeat(60)}`)
    expect(Array.from(emojiName).length).toBeLessThanOrEqual(61)
    expect(emojiName).not.toContain('\uFFFD')
  })

  it('格式化文件大小', () => {
    expect(formatSize(512)).toBe('512 B')
    expect(formatSize(1024)).toBe('1 KB')
    expect(formatSize(3180)).toBe('3.1 KB')
    expect(formatSize(2 * 1024 * 1024)).toBe('2 MB')
    expect(formatSize(null)).toBe('')
  })
})
