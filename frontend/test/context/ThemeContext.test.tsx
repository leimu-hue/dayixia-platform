import { act, fireEvent, render, screen } from '@testing-library/react'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { ThemeMode, ThemeProvider, useThemeMode } from '@/context/ThemeContext'

function ThemeProbe() {
  const { mode, resolvedTheme, setMode } = useThemeMode()

  return (
    <div>
      <span data-testid="mode">{mode}</span>
      <span data-testid="resolved-theme">{resolvedTheme}</span>
      <button onClick={() => setMode(ThemeMode.Dark)}>深色</button>
      <button onClick={() => setMode(ThemeMode.Light)}>浅色</button>
      <button onClick={() => setMode(ThemeMode.System)}>跟随系统</button>
    </div>
  )
}

function renderThemeProbe() {
  document.head.innerHTML = `
    <meta name="color-scheme" content="light dark">
    <meta name="theme-color" content="#2E5BFF">
  `
  return render(
    <ThemeProvider>
      <ThemeProbe />
    </ThemeProvider>,
  )
}

describe('ThemeProvider', () => {
  beforeEach(() => {
    localStorage.clear()
  })

  it('uses the system preference when no explicit preference is stored', () => {
    renderThemeProbe()

    expect(screen.getByTestId('mode')).toHaveTextContent(ThemeMode.System)
    expect(screen.getByTestId('resolved-theme')).toHaveTextContent(ThemeMode.Light)
    expect(document.querySelector('meta[name="color-scheme"]')).toHaveAttribute(
      'content',
      'light dark',
    )
  })

  it('persists an explicit theme and clears it when returning to system mode', () => {
    renderThemeProbe()

    fireEvent.click(screen.getByRole('button', { name: '深色' }))
    expect(screen.getByTestId('mode')).toHaveTextContent(ThemeMode.Dark)
    expect(screen.getByTestId('resolved-theme')).toHaveTextContent(ThemeMode.Dark)
    expect(localStorage.getItem('dayixia.theme')).toBe(ThemeMode.Dark)
    expect(document.querySelector('meta[name="color-scheme"]')).toHaveAttribute('content', 'dark')

    fireEvent.click(screen.getByRole('button', { name: '跟随系统' }))
    expect(screen.getByTestId('mode')).toHaveTextContent(ThemeMode.System)
    expect(localStorage.getItem('dayixia.theme')).toBeNull()
    expect(document.querySelector('meta[name="color-scheme"]')).toHaveAttribute(
      'content',
      'light dark',
    )
  })

  it('restores a saved theme on startup', () => {
    localStorage.setItem('dayixia.theme', ThemeMode.Dark)
    renderThemeProbe()

    expect(screen.getByTestId('mode')).toHaveTextContent(ThemeMode.Dark)
    expect(screen.getByTestId('resolved-theme')).toHaveTextContent(ThemeMode.Dark)
  })

  it('tracks operating system changes only while system mode is selected', () => {
    let onSystemThemeChange: ((event: MediaQueryListEvent) => void) | undefined
    const originalMatchMedia = window.matchMedia.bind(window)
    vi.spyOn(window, 'matchMedia').mockImplementation((query) => {
      const media = originalMatchMedia(query)
      if (query !== '(prefers-color-scheme: dark)') return media
      return {
        ...media,
        matches: false,
        addEventListener: (_type: string, listener: EventListenerOrEventListenerObject) => {
          onSystemThemeChange = listener as (event: MediaQueryListEvent) => void
        },
        removeEventListener: () => undefined,
      } as MediaQueryList
    })

    renderThemeProbe()
    act(() => onSystemThemeChange?.({ matches: true } as MediaQueryListEvent))
    expect(screen.getByTestId('resolved-theme')).toHaveTextContent(ThemeMode.Dark)

    fireEvent.click(screen.getByRole('button', { name: '浅色' }))
    act(() => onSystemThemeChange?.({ matches: false } as MediaQueryListEvent))
    expect(screen.getByTestId('mode')).toHaveTextContent(ThemeMode.Light)
    expect(screen.getByTestId('resolved-theme')).toHaveTextContent(ThemeMode.Light)
  })

  it('synchronizes a theme preference changed in another tab', () => {
    renderThemeProbe()

    act(() => {
      window.dispatchEvent(
        new StorageEvent('storage', { key: 'dayixia.theme', newValue: ThemeMode.Dark }),
      )
    })

    expect(screen.getByTestId('mode')).toHaveTextContent(ThemeMode.Dark)
    expect(screen.getByTestId('resolved-theme')).toHaveTextContent(ThemeMode.Dark)
  })
})
