/** 推荐问题在编辑框里按行展示：一行一条，忽略空行。 */

export function splitQuestions(text: string | undefined): string[] {
  if (!text) return []
  return text
    .split('\n')
    .map((line) => line.trim())
    .filter((line) => line.length > 0)
}

export function joinQuestions(questions: string[]): string {
  return questions.join('\n')
}
