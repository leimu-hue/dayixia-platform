import { XProvider } from '@ant-design/x'
import xZhCN from '@ant-design/x/locale/zh_CN'
import { App as AntdApp, theme as antdTheme, type ThemeConfig } from 'antd'
import antdZhCN from 'antd/locale/zh_CN'
import { createContext, useContext, useEffect, useState, type ReactNode } from 'react'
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
const locale = { ...antdZhCN, ...xZhCN }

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
  return mode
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
    // Theme changes still take effect for this page when storage is unavailable.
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
      <div className={themeStyles['themeRoot'] ?? ''}>
        <XProvider locale={locale} theme={themeConfig}>
          <AntdApp>{children}</AntdApp>
        </XProvider>
      </div>
    </ThemeContext.Provider>
  )
}

export function useThemeMode(): ThemeContextValue {
  const context = useContext(ThemeContext)
  if (!context) throw new Error('useThemeMode must be used within ThemeProvider')
  return context
}
