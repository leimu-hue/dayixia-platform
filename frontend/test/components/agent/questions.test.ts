import { describe, expect, it } from 'vitest'
import { joinQuestions, splitQuestions } from '@/components/agent/questions'

describe('splitQuestions', () => {
  it('按行拆分并去掉空行与首尾空白', () => {
    expect(splitQuestions('  第一行 \n\n 第二行\n')).toEqual(['第一行', '第二行'])
  })

  it('空文本返回空数组', () => {
    expect(splitQuestions(undefined)).toEqual([])
    expect(splitQuestions('')).toEqual([])
  })
})

describe('joinQuestions', () => {
  it('用换行拼回编辑态', () => {
    expect(joinQuestions(['a', 'b'])).toBe('a\nb')
  })

  it('空数组返回空串', () => {
    expect(joinQuestions([])).toBe('')
  })
})
