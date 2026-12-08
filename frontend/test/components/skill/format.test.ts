import { describe, expect, it } from 'vitest'

import {
  formatMetadataValue,
  formatSkillSize,
  isRemoteSkill,
  lastPathSegment,
  parentPath,
  shortenSourceUrl,
} from '@/components/skill/format'

describe('formatSkillSize', () => {
  it('0 与非法值展示为 0 B', () => {
    expect(formatSkillSize(0)).toBe('0 B')
    expect(formatSkillSize(-1)).toBe('0 B')
    expect(formatSkillSize(Number.NaN)).toBe('0 B')
  })

  it('小于 1 KB 按字节展示', () => {
    expect(formatSkillSize(980)).toBe('980 B')
  })

  it('KB 与 MB 保留一位小数', () => {
    expect(formatSkillSize(3180)).toBe('3.1 KB')
    expect(formatSkillSize(10 * 1024 * 1024)).toBe('10.0 MB')
  })
})

describe('isRemoteSkill', () => {
  it('只有 GitHub 与远程地址支持同步', () => {
    expect(isRemoteSkill('GITHUB')).toBe(true)
    expect(isRemoteSkill('URL')).toBe(true)
    expect(isRemoteSkill('UPLOAD')).toBe(false)
  })
})

describe('shortenSourceUrl', () => {
  it('去掉协议前缀与末尾斜杠', () => {
    expect(shortenSourceUrl('https://github.com/dayixia/skills/')).toBe(
      'github.com/dayixia/skills',
    )
    expect(shortenSourceUrl('http://example.com/a.zip')).toBe('example.com/a.zip')
  })

  it('空地址展示为占位符', () => {
    expect(shortenSourceUrl('')).toBe('—')
  })
})

describe('路径工具', () => {
  it('取最后一段作为文件名', () => {
    expect(lastPathSegment('references/table-patterns.md')).toBe('table-patterns.md')
    expect(lastPathSegment('SKILL.md')).toBe('SKILL.md')
  })

  it('取目录部分，根目录返回空串', () => {
    expect(parentPath('references/table-patterns.md')).toBe('references')
    expect(parentPath('assets/a/b.md')).toBe('assets/a')
    expect(parentPath('SKILL.md')).toBe('')
  })
})

describe('formatMetadataValue', () => {
  it('空值展示占位符', () => {
    expect(formatMetadataValue(null)).toBe('—')
    expect(formatMetadataValue(undefined)).toBe('—')
    expect(formatMetadataValue('')).toBe('—')
  })

  it('基本类型按字面展示', () => {
    expect(formatMetadataValue('dayixia')).toBe('dayixia')
    expect(formatMetadataValue(1)).toBe('1')
    expect(formatMetadataValue(false)).toBe('false')
  })

  it('对象与数组按 JSON 展示', () => {
    expect(formatMetadataValue({ a: 1 })).toBe('{"a":1}')
    expect(formatMetadataValue(['x', 'y'])).toBe('["x","y"]')
  })
})
