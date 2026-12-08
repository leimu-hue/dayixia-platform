/**
 * 测试环境公共初始化：由 vite.config.ts 的 test.setupFiles 引入。
 *
 * 只放全局钩子，不放业务代码。computed-style 等 antd 运行时依赖的浏览器 API
 * 在 jsdom 下的缺失统一在这里补齐，测试文件里不再各自 mock。
 */
import '@testing-library/jest-dom/vitest'
import { cleanup } from '@testing-library/react'
import { afterEach } from 'vitest'

// 未开启 vitest globals 时 RTL 不会自动注册清理，手动挂一个，避免用例之间残留 DOM
afterEach(cleanup)

// jsdom 也没有 ResizeObserver：antd 的 Table（固定列 / 滚动）依赖它观察尺寸
if (typeof globalThis.ResizeObserver !== 'function') {
  class ResizeObserverStub {
    observe(): void {}
    unobserve(): void {}
    disconnect(): void {}
  }
  globalThis.ResizeObserver = ResizeObserverStub as unknown as typeof ResizeObserver
}
// jsdom 没有 matchMedia：antd 的响应式观察器（Table / Grid / ProLayout）挂载时会直接调用
if (typeof window.matchMedia !== 'function') {
  window.matchMedia = (query: string): MediaQueryList =>
    ({
      matches: false,
      media: query,
      onchange: null,
      addEventListener: () => undefined,
      removeEventListener: () => undefined,
      addListener: () => undefined,
      removeListener: () => undefined,
      dispatchEvent: () => false,
    }) as MediaQueryList
}
