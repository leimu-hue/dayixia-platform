import tseslint from 'typescript-eslint'
import reactCompiler from 'eslint-plugin-react-compiler'
import reactHooks from 'eslint-plugin-react-hooks'

const relativeImportPattern = {
  group: ['./*', '../*'],
  message: '统一使用 @/ 别名引用 src 下的模块，不写相对路径导入。',
}

const forbiddenHtmlSyntax = [
  {
    selector: "JSXAttribute[name.name='dangerouslySetInnerHTML']",
    message: '禁止使用 dangerouslySetInnerHTML；Markdown/富文本走受控组件。',
  },
  {
    selector: "AssignmentExpression[left.property.name='innerHTML']",
    message: '禁止直接写 innerHTML；禁止手拼 HTML 字符串。',
  },
  {
    selector: "MemberExpression[property.name='innerHTML']",
    message: '禁止读取或操作 innerHTML；使用受控组件与 DOM 引用方法。',
  },
]

export default tseslint.config(
  { ignores: ['dist/**'] },
  {
    files: ['**/*.{ts,tsx}'],
    extends: [
      tseslint.configs.recommended,
      reactHooks.configs.flat.recommended,
      reactCompiler.configs.recommended,
    ],
    rules: {
      '@typescript-eslint/no-explicit-any': 'error',
      'no-restricted-imports': ['error', { patterns: [relativeImportPattern] }],
    },
  },
  {
    files: ['src/**/*.{ts,tsx}'],
    rules: {
      'no-restricted-syntax': ['error', ...forbiddenHtmlSyntax],
    },
  },
  {
    files: [
      'src/pages/**/*.{ts,tsx}',
      'src/components/**/*.{ts,tsx}',
      'src/context/**/*.{ts,tsx}',
      'src/router/**/*.{ts,tsx}',
    ],
    rules: {
      'no-restricted-globals': [
        'error',
        {
          name: 'fetch',
          message: '页面和组件不直接调用 fetch；请求统一通过 api/ 领域模块发出。',
        },
      ],
      'no-restricted-imports': [
        'error',
        {
          patterns: [
            relativeImportPattern,
            {
              group: ['@/api/client'],
              message:
                'client 仅允许在 api/ 内引用；页面和组件从 @/api/errors 读取错误类型与展示工具，或调用 api/ 领域函数。',
            },
          ],
        },
      ],
    },
  },
)
