/// <reference types="vitest/config" />
import { defineConfig, loadEnv } from 'vite'
import react from '@vitejs/plugin-react'

export default defineConfig(({ mode }) => {
  // .env / .env.local 里的 VITE_* 变量；shell export 的同名变量优先（可用变量见 .env.example）
  const env = loadEnv(mode, '.', 'VITE_')

  // 后端地址：默认 8080，可用 VITE_API_TARGET 覆盖（8080 被其他进程占用时本地联调）
  const apiTarget = env['VITE_API_TARGET'] || 'http://localhost:8080'

  return {
    plugins: [
      react({
        // React Compiler：自动对组件做细粒度 memo 化，业务代码默认不必手写 useMemo/useCallback
        compiler: true,
      }),
    ],
    resolve: {
      alias: {
        // 全站统一用 @/ 引用 src 下的模块（tsconfig paths 保持同名映射）
        '@': '/src',
        // react-syntax-highlighter@16 的语言表仍按 highlight.js 9.x 的路径引用 sql_more，
        // 但它依赖的 highlight.js 10 已把该语言并入 sql；不改上游包，构建期直接映射过去。
        // 缺这条时 Linux 上的 rolldown 会把它当成未解析依赖直接判定构建失败。
        'highlight.js/lib/languages/sql_more.js': 'highlight.js/lib/languages/sql.js',
      },
    },
    server: {
      port: 5173,
      proxy: {
        // 开发环境将 /api 请求代理到后端
        '/api': {
          target: apiTarget,
          changeOrigin: true,
        },
      },
    },
    build: {
      rolldownOptions: {
        output: {
          // 技能详情抽屉里的 Markdown 渲染与代码高亮单独成块：这两组依赖只在打开抽屉时才用到，
          // 且版本变动频率远低于业务代码，拆出去后发版能命中浏览器缓存，业务 chunk 也不会被撑大。
          // 注意：拆分只改变「哪些字节放在哪个文件」，不减少总下载量。
          codeSplitting: {
            groups: [
              {
                name: 'vendor-markdown',
                test: /node_modules[\\/](@ant-design[\\/]x-markdown|marked|dompurify|html-react-parser)[\\/]/,
                priority: 20,
              },
              {
                // CodeHighlighter 的 FullPrismHighlighter 会经 refractor/all 把整套 Prism 语言表拉进来，
                // 这是 vendor-syntax 超过 500 kB 的主因。语言表按首字母切成两块（原始体积 a-l 约 483 KB、
                // m-z 约 452 KB），单独成块后可避开 500 kB 警告，也便于后续缓存命中。
                name: 'vendor-syntax-languages-a-l',
                test: /node_modules[\\/]refractor[\\/]lang[\\/][a-l]/,
                priority: 30,
              },
              {
                name: 'vendor-syntax-languages-m-z',
                test: /node_modules[\\/]refractor[\\/]lang[\\/][m-z]/,
                priority: 30,
              },
              {
                name: 'vendor-syntax',
                test: /node_modules[\\/](react-syntax-highlighter|refractor)[\\/]/,
                priority: 20,
              },
            ],
          },
        },
      },
    },
    test: {
      // 组件测试需要 DOM 环境；纯函数测试同样跑在 jsdom 下，避免同一个仓库两套环境
      environment: 'jsdom',
      // 测试集中放在 test/ 下，目录结构与 src/ 镜像；src/ 只留业务代码
      include: ['test/**/*.{test,spec}.{ts,tsx}'],
      setupFiles: ['./test/setup.ts'],
      // 每个用例前恢复被 spy 的原实现，避免用例之间相互污染
      restoreMocks: true,
    },
  }
})
