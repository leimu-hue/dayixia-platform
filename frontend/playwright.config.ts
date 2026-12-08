import { defineConfig } from '@playwright/test'

/**
 * 端到端测试配置。
 *
 * <p>只覆盖「管理台 + 真实后端」的联调链路：后端由调用方先行启动（默认 18080），
 * 前端 dev server 由 webServer 负责，代理目标指向该后端。浏览器复用本机 Chrome，
 * 不额外下载 Playwright 自带浏览器，便于在受限网络下执行。
 */
export default defineConfig({
  testDir: './e2e',
  timeout: 90_000,
  expect: { timeout: 10_000 },
  fullyParallel: false,
  workers: 1,
  retries: 0,
  reporter: [['list']],
  use: {
    baseURL: 'http://localhost:5199',
    channel: 'chrome',
    trace: 'retain-on-failure',
    screenshot: 'only-on-failure',
    locale: 'zh-CN',
  },
  webServer: {
    command: 'pnpm exec vite --port 5199 --strictPort',
    url: 'http://localhost:5199',
    reuseExistingServer: true,
    timeout: 120_000,
    env: { VITE_API_TARGET: 'http://localhost:18080' },
  },
})
