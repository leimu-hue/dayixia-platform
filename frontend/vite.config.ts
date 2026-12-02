import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'

export default defineConfig({
  plugins: [
    react({
      // React Compiler：自动对组件做细粒度 memo 化，业务代码默认不必手写 useMemo/useCallback
      compiler: true,
    }),
  ],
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
})
