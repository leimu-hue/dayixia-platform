/// <reference types="vitest/config" />
import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'

export default defineConfig({
  plugins: [
    react({
      // React Compiler：自动对组件做细粒度 memo 化，业务代码默认不必手写 useMemo/useCallback
      compiler: true,
    }),
  ],
  resolve: {
    // 全站统一用 @/ 引用 src 下的模块（tsconfig paths 保持同名映射）
    alias: { '@': '/src' },
  },
  server: {
    port: 5173,
    proxy: {
      // 开发环境将 /api 请求代理到后端
      '/api': {
        target: 'http://localhost:8080',
        changeOrigin: true,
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
})
