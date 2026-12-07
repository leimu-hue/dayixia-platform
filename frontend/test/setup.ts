/**
 * 测试环境公共初始化：由 vite.config.ts 的 test.setupFiles 引入。
 *
 * 只放全局钩子，不放业务代码。computed-style 等 antd 运行时依赖的浏览器 API
 * 在 jsdom 下的缺失统一在这里补齐，测试文件里不再各自 mock。
 */
import '@testing-library/jest-dom/vitest'
