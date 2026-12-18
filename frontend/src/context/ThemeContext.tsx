import { App as AntdApp, ConfigProvider, theme as antdTheme, type ThemeConfig } from 'antd'
import antdZhCN from 'antd/locale/zh_CN'
import { createContext, useContext, useEffect, useState, type CSSProperties, type ReactNode } from 'react'
import themeStyles from '@/theme.module.css'

export const ThemeMode = {
  System: 'system',
  Light: 'light',
  Dark: 'dark',
} as const

export type ThemeMode = (typeof ThemeMode)[keyof typeof ThemeMode]
export type ResolvedTheme = Exclude<ThemeMode, 'system'>

interface ThemeContextValue {
  mode: ThemeMode
  resolvedTheme: ResolvedTheme
  setMode: (mode: ThemeMode) => void
}

interface ThemeProviderProps {
  children: ReactNode
}

const STORAGE_KEY = 'dayixia.theme'
const COLOR_SCHEME_QUERY = '(prefers-color-scheme: dark)'
const ThemeContext = createContext<ThemeContextValue | null>(null)

export function isThemeMode(value: string | null): value is ThemeMode {
  return value === ThemeMode.Light || value === ThemeMode.Dark || value === ThemeMode.System
}

export function readThemeMode(): ThemeMode {
  try {
    const stored = localStorage.getItem(STORAGE_KEY)
    return stored === ThemeMode.Light || stored === ThemeMode.Dark ? stored : ThemeMode.System
  } catch {
    return ThemeMode.System
  }
}

export function resolveTheme(mode: ThemeMode, prefersDark: boolean): ResolvedTheme {
  if (mode === ThemeMode.System) return prefersDark ? ThemeMode.Dark : ThemeMode.Light
  return mode === ThemeMode.Dark ? ThemeMode.Dark : ThemeMode.Light
}

function updateDocumentTheme(mode: ThemeMode, resolvedTheme: ResolvedTheme) {
  const colorScheme = document.querySelector<HTMLMetaElement>('meta[name="color-scheme"]')
  if (colorScheme) colorScheme.content = mode === ThemeMode.System ? 'light dark' : mode

  const themeColor = document.querySelector<HTMLMetaElement>('meta[name="theme-color"]')
  if (themeColor) themeColor.content = resolvedTheme === ThemeMode.Dark ? '#10141C' : '#2E5BFF'
}

function persistThemeMode(mode: ThemeMode) {
  try {
    if (mode === ThemeMode.System) {
      localStorage.removeItem(STORAGE_KEY)
    } else {
      localStorage.setItem(STORAGE_KEY, mode)
    }
  } catch {
    // Theme changes still take effect on this page when storage is unavailable.
  }
}

function createThemeConfig(resolvedTheme: ResolvedTheme): ThemeConfig {
  const dark = resolvedTheme === ThemeMode.Dark

  return {
    algorithm: dark ? antdTheme.darkAlgorithm : antdTheme.defaultAlgorithm,
    token: {
      colorPrimary: dark ? '#4B64D2' : '#2E5BFF',
      colorLink: dark ? '#A7BAFF' : '#2E5BFF',
      colorBgLayout: dark ? '#10141C' : '#F4F6FB',
      borderRadius: 8,
      fontFamily:
        "-apple-system, BlinkMacSystemFont, 'Segoe UI', 'PingFang SC', 'Hiragino Sans GB', 'Microsoft YaHei', sans-serif",
    },
    components: {
      Menu: {
        itemHeight: 40,
        itemBorderRadius: 10,
        itemMarginInline: 8,
        itemSelectedBg: dark ? 'rgba(143, 167, 255, 0.2)' : '#EDF1FF',
        itemHoverBg: dark ? 'rgba(255, 255, 255, 0.07)' : 'rgba(27, 33, 53, 0.05)',
        activeBarBorderWidth: 0,
      },
    },
  }
}

type AntdToken = ReturnType<typeof antdTheme.useToken>['token']
type CssVarStyle = CSSProperties & Record<`--${string}`, string>

/**
 * agentic-ui 组件依赖一套全局设计 token（--color-gray-* / --shadow-* 等）。
 * 这里直接从 antd 当前主题的 token 派生，随明暗算法与业务自定义 token 自动变化，
 * 不再维护第二套硬编码色板。
 */
function createAgenticUiVars(token: AntdToken): CssVarStyle {
  const font = token.fontFamily
  const fontSize = `${token.fontSize}px`
  const lineHeight = String(token.lineHeight)
  return {
    '--color-gray-bg-card-white': token.colorBgElevated,
    '--color-gray-bg-card-light': token.colorFillTertiary,
    '--color-gray-bg-page': token.colorBgLayout,
    '--color-gray-bg-page-light': token.colorBgContainer,
    '--color-gray-bg-page-dark': token.colorBgLayout,
    '--color-gray-bg-gray-3': token.colorFillTertiary,
    '--color-gray-bg-tip': token.colorFillQuaternary,
    '--color-gray-bg-active': token.colorFillSecondary,
    '--color-gray-bg-transparent': 'transparent',
    '--color-gray-border-light': token.colorBorderSecondary,
    '--color-gray-border-default': token.colorBorder,
    '--color-gray-border-dark': token.colorBorder,
    '--color-gray-text': token.colorText,
    '--color-gray-text-default': token.colorText,
    '--color-gray-text-secondary': token.colorTextSecondary,
    '--color-gray-text-tertiary': token.colorTextTertiary,
    '--color-gray-text-quaternary': token.colorTextQuaternary,
    '--color-gray-text-light': token.colorTextTertiary,
    '--color-gray-text-disabled': token.colorTextPlaceholder,
    '--color-gray-contrast': token.colorBgLayout,
    '--color-gray-control-fill-primary': token.colorText,
    '--color-gray-control-fill-primary-hover': token.colorText,
    '--color-gray-control-fill-primary-active': token.colorText,
    '--color-gray-control-fill-secondary': token.colorFillTertiary,
    '--color-gray-control-fill-secondary-hover': token.colorFillSecondary,
    '--color-gray-control-fill-secondary-active': token.colorFill,
    '--color-gray-control-fill-hover': token.colorFillSecondary,
    '--color-gray-control-fill-active': token.colorFill,
    '--color-gray-control-fill-pressed': token.colorFill,
    '--color-gray-a4': token.colorTextTertiary,
    '--color-gray-a9': token.colorTextQuaternary,
    '--color-bg-container': token.colorBgContainer,
    '--color-text-secondary': token.colorTextSecondary,
    '--color-text-tertiary': token.colorTextTertiary,
    '--color-fill-quaternary': token.colorFillQuaternary,
    '--color-primary': token.colorPrimary,
    '--color-primary-hover': token.colorPrimaryBg,
    '--color-primary-bg-page': token.colorBgContainer,
    '--color-primary-bg-tip': token.colorPrimaryBg,
    '--color-primary-control-fill-primary': token.colorPrimary,
    '--color-primary-control-fill-border-active': token.colorPrimary,
    '--color-primary-control-fill-secondary-hover': token.colorPrimaryBgHover,
    '--color-primary-text-default': token.colorText,
    '--color-primary-text-secondary': token.colorTextSecondary,
    '--color-primary-text-disabled': token.colorTextDisabled,
    '--color-error': token.colorError,
    '--color-error-bg': token.colorErrorBg,
    '--color-warning': token.colorWarning,
    '--color-warning-bg': token.colorWarningBg,
    '--color-success-bg': token.colorSuccessBg,
    '--color-info-bg': token.colorInfoBg,
    '--color-red-text-default': token.colorErrorText,
    '--color-red-text-secondary': token.colorErrorText,
    '--color-red-border-default': token.colorErrorBorder,
    '--color-red-border-light': token.colorErrorBorder,
    '--color-red-bg-page-light': token.colorErrorBg,
    '--color-red-control-fill-primary': token.colorError,
    '--color-blue-text': token.colorInfoText,
    '--color-blue-text-default': token.colorInfoText,
    '--color-blue-control-fill-primary': token.colorInfo,
    '--color-green-text': token.colorSuccessText,
    '--color-green-text-default': token.colorSuccessText,
    '--color-green-control-fill-primary': token.colorSuccess,
    '--color-orange-text': token.colorWarningText,
    '--color-purple-text': token.colorPrimaryText,
    '--color-yellow-bg-tip': token.colorWarningBg,
    '--color-yellow-text-secondary': token.colorWarningText,
    '--color-sub1-2': token.colorFillQuaternary,
    '--color-sub2-2': token.colorFillTertiary,
    '--shadow-control-base': `0 0 0 1px ${token.colorBorder}, ${token.boxShadowSecondary}`,
    '--shadow-control-lg': `0 0 0 1px ${token.colorPrimaryBorder}, ${token.boxShadowSecondary}, 0 0 0 3px ${token.colorPrimaryBg}`,
    '--shadow-border-base': `0 0 0 1px ${token.colorBorderSecondary}`,
    '--shadow-card-base': token.boxShadowTertiary,
    '--shadow-popover-base': token.boxShadowSecondary,

    '--font-family-base': font,
    '--font-family-text': font,
    '--font-size-base': fontSize,
    '--font-size-sm': `${token.fontSizeSM}px`,
    '--font-size-lg': `${token.fontSizeLG}px`,
    '--font-size-xl': `${token.fontSizeXL}px`,
    '--font-size-h6': `${token.fontSizeHeading5}px`,
    '--line-height-base': lineHeight,
    '--line-height-xs': '20px',
    '--font-text-body-base': `400 ${fontSize}/${lineHeight} ${font}`,
    '--font-text-body-sm': `400 ${token.fontSizeSM}px/${lineHeight} ${font}`,
    '--font-text-body-lg': `400 ${token.fontSizeLG}px/${lineHeight} ${font}`,
    '--font-text-body-emphasized-base': `${token.fontWeightStrong} ${fontSize}/${lineHeight} ${font}`,
    '--font-text-body-emphasized-sm': `${token.fontWeightStrong} ${token.fontSizeSM}px/${lineHeight} ${font}`,
    '--font-text-paragraph-base': `400 ${fontSize}/1.7 ${font}`,
    '--font-text-paragraph-lg': `400 ${token.fontSizeLG}px/1.7 ${font}`,
    '--font-text-paragraph-sm': `400 ${token.fontSizeSM}px/1.7 ${font}`,
    '--font-text-code-base': '400 12.5px/1.7 ui-monospace, SFMono-Regular, Menlo, Consolas, monospace',
    '--font-text-h5-base': `${token.fontWeightStrong} ${fontSize}/1.4 ${font}`,
    '--font-text-h6-base': `${token.fontWeightStrong} 13px/1.4 ${font}`,
    '--font-text-number-xs': `500 ${token.fontSizeSM}px/1.4 ${font}`,
    '--letter-spacing-base': 'normal',
    '--letter-spacing-body-base': 'normal',
    '--letter-spacing-body-sm': 'normal',
    '--letter-spacing-body-emphasized-base': 'normal',
    '--letter-spacing-body-emphasized-sm': 'normal',
    '--letter-spacing-paragraph-base': 'normal',
    '--letter-spacing-paragraph-lg': 'normal',
    '--letter-spacing-paragraph-sm': 'normal',
    '--letter-spacing-h5-base': 'normal',
    '--letter-spacing-number-xs': 'normal',
    '--padding-1x': `${token.paddingXXS}px`,
    '--padding-1-5x': `${token.paddingXXS + 2}px`,
    '--padding-2x': `${token.paddingXS}px`,
    '--padding-3x': `${token.paddingSM}px`,
    '--padding-4x': `${token.padding}px`,
    '--margin-0-5x': `${token.marginXXS}px`,
    '--margin-1x': `${token.marginXS / 2}px`,
    '--margin-2x': `${token.marginXS}px`,
    '--margin-3x': `${token.marginSM}px`,
    '--margin-4x': `${token.margin}px`,
    '--margin-8x': `${token.marginXL}px`,
    '--height-control-xs': `${token.controlHeightXS}px`,
    '--radius-base': `${token.borderRadius}px`,
    '--radius-card-base': `${token.borderRadiusLG}px`,
    '--radius-card-lg': `${token.borderRadiusLG + 4}px`,
    '--radius-control-base': `${token.borderRadiusLG}px`,
    '--radius-control-sm': `${token.borderRadiusSM}px`,
    '--radius-control-xs': `${token.borderRadiusXS}px`,
    '--agentic-ui-content-padding': `${token.paddingSM}px`,
    '--agentic-ui-content-padding-sm': `${token.paddingXS}px`,
    '--agentic-ui-mobile-content-padding': `${token.paddingXS}px`,
    '--agentic-ui-input-field-editor-content-padding-sm': `${token.paddingXS}px`,
    '--agentic-ui-mobile-input-field-editor-content-padding': `${token.paddingXS}px`,
    '--agentic-ui-editor-table-cell-padding-default': `${token.paddingXS}px`,
    '--agentic-ui-mark-bg': 'transparent',
    '--agentic-ui-mark-color': 'inherit',
    '--agentic-ui-comment-highlight-color': token.colorWarningBg,
    '--text-swap-dur': '200ms',
    '--text-swap-ease': 'ease-out',
    '--text-swap-blur': '2px',
    '--text-swap-translate-y': '8px',
    '--resize-dur': '200ms',
    '--resize-ease': 'ease-out',
  }
}

function ThemedRoot({ children }: { children: ReactNode }) {
  const { token } = antdTheme.useToken()
  return (
    <div className={themeStyles['themeRoot'] ?? ''} style={createAgenticUiVars(token)}>
      <AntdApp>{children}</AntdApp>
    </div>
  )
}

export function ThemeProvider({ children }: ThemeProviderProps) {
  const [mode, setModeState] = useState<ThemeMode>(readThemeMode)
  const [prefersDark, setPrefersDark] = useState(
    () => window.matchMedia(COLOR_SCHEME_QUERY).matches,
  )
  const resolvedTheme = resolveTheme(mode, prefersDark)

  useEffect(() => {
    const media = window.matchMedia(COLOR_SCHEME_QUERY)
    const syncSystemTheme = (event: MediaQueryListEvent) => setPrefersDark(event.matches)
    media.addEventListener('change', syncSystemTheme)

    return () => media.removeEventListener('change', syncSystemTheme)
  }, [])

  useEffect(() => {
    const syncOtherTab = (event: StorageEvent) => {
      if (event.key !== STORAGE_KEY && event.key !== null) return
      const nextMode = isThemeMode(event.newValue) ? event.newValue : ThemeMode.System
      setModeState(nextMode)
    }

    window.addEventListener('storage', syncOtherTab)
    return () => window.removeEventListener('storage', syncOtherTab)
  }, [])

  useEffect(() => {
    updateDocumentTheme(mode, resolvedTheme)
  }, [mode, resolvedTheme])

  const setMode = (nextMode: ThemeMode) => {
    persistThemeMode(nextMode)
    updateDocumentTheme(nextMode, resolveTheme(nextMode, prefersDark))
    setModeState(nextMode)
  }

  const themeConfig = createThemeConfig(resolvedTheme)

  return (
    <ThemeContext.Provider value={{ mode, resolvedTheme, setMode }}>
      <ConfigProvider locale={antdZhCN} theme={themeConfig}>
        <ThemedRoot>{children}</ThemedRoot>
      </ConfigProvider>
    </ThemeContext.Provider>
  )
}

export function useThemeMode(): ThemeContextValue {
  const context = useContext(ThemeContext)
  if (!context) throw new Error('useThemeMode must be used within ThemeProvider')
  return context
}
