import { CheckOutlined, DesktopOutlined, MoonOutlined, SunOutlined } from '@ant-design/icons'
import { Button, Dropdown, type MenuProps } from 'antd'
import {
  isThemeMode,
  ThemeMode,
  useThemeMode,
  type ThemeMode as ThemeModeType,
} from '@/context/ThemeContext'

const THEME_MODE_LABELS: Record<ThemeModeType, string> = {
  [ThemeMode.System]: '跟随系统',
  [ThemeMode.Light]: '浅色',
  [ThemeMode.Dark]: '深色',
}

export function themeModeLabel(mode: ThemeModeType): string {
  return THEME_MODE_LABELS[mode]
}

export function themeMenuItems(mode: ThemeModeType): NonNullable<MenuProps['items']> {
  return [
    {
      key: ThemeMode.System,
      label: THEME_MODE_LABELS[ThemeMode.System],
      icon: mode === ThemeMode.System ? <CheckOutlined /> : <DesktopOutlined />,
    },
    {
      key: ThemeMode.Light,
      label: THEME_MODE_LABELS[ThemeMode.Light],
      icon: mode === ThemeMode.Light ? <CheckOutlined /> : <SunOutlined />,
    },
    {
      key: ThemeMode.Dark,
      label: THEME_MODE_LABELS[ThemeMode.Dark],
      icon: mode === ThemeMode.Dark ? <CheckOutlined /> : <MoonOutlined />,
    },
  ]
}

export default function ThemeSwitcher() {
  const { mode, resolvedTheme, setMode } = useThemeMode()
  const label = themeModeLabel(mode)
  const Icon = resolvedTheme === ThemeMode.Dark ? MoonOutlined : SunOutlined

  return (
    <Dropdown
      trigger={['click']}
      menu={{
        items: themeMenuItems(mode),
        onClick: ({ key }) => {
          if (isThemeMode(key)) setMode(key)
        },
      }}
    >
      <Button
        className="text-fg-secondary"
        type="text"
        icon={<Icon />}
        aria-label={`外观：${label}`}
        title={`外观：${label}`}
      >
        外观
      </Button>
    </Dropdown>
  )
}
