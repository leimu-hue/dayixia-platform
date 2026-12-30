import { CheckOutlined, DesktopOutlined, MoonOutlined, SunOutlined } from '@ant-design/icons'
import { Button, Dropdown, type MenuProps } from 'antd'
import {
  isThemeMode,
  ThemeMode,
  useThemeMode,
  type ThemeMode as ThemeModeType,
} from '@/context/ThemeContext'

export function themeModeLabel(mode: ThemeModeType): string {
  if (mode === ThemeMode.System) return '跟随系统'
  return mode === ThemeMode.Light ? '浅色' : '深色'
}

export function themeMenuItems(mode: ThemeModeType): NonNullable<MenuProps['items']> {
  return [
    {
      key: ThemeMode.System,
      label: '跟随系统',
      icon: mode === ThemeMode.System ? <CheckOutlined /> : <DesktopOutlined />,
    },
    {
      key: ThemeMode.Light,
      label: '浅色',
      icon: mode === ThemeMode.Light ? <CheckOutlined /> : <SunOutlined />,
    },
    {
      key: ThemeMode.Dark,
      label: '深色',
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
