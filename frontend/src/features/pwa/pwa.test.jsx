import { act, fireEvent, render, renderHook, screen } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { detectPlatform, isStandalone } from './platform'
import { initInstallPrompt, resetInstallPromptForTests } from './installPrompt'
import InstallApp from './InstallApp'
import SettingsMenu from '../../pages/settings/SettingsMenu'
import { useVisualViewport } from '../../hooks/useVisualViewport'

vi.mock('../../features/auth/hooks/useAuth', () => ({ useAuth: () => ({ logout: vi.fn() }) }))
vi.mock('../../features/admin/hooks/useIsStaff', () => ({ useIsStaff: () => 'user' }))
vi.mock('../../features/admin/hooks/useIsAdmin', () => ({ useIsAdmin: () => 'user' }))

const IPHONE_SAFARI = 'Mozilla/5.0 (iPhone; CPU iPhone OS 17_4 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.4 Mobile/15E148 Safari/604.1'
const IPHONE_CHROME = 'Mozilla/5.0 (iPhone; CPU iPhone OS 17_4 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) CriOS/123.0 Mobile/15E148 Safari/604.1'
const ANDROID_CHROME = 'Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/123.0 Mobile Safari/537.36'
const DESKTOP_CHROME = 'Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/123.0 Safari/537.36'

function setUserAgent(ua) {
  vi.spyOn(navigator, 'userAgent', 'get').mockReturnValue(ua)
}

function setStandalone(value) {
  window.matchMedia = vi.fn().mockImplementation((query) => ({
    matches: value && query === '(display-mode: standalone)',
    media: query,
    addEventListener: vi.fn(),
    removeEventListener: vi.fn(),
  }))
}

function fireInstallPrompt(outcome = 'accepted') {
  const event = new Event('beforeinstallprompt', { cancelable: true })
  event.prompt = vi.fn().mockResolvedValue()
  event.userChoice = Promise.resolve({ outcome })
  act(() => { window.dispatchEvent(event) })
  return event
}

beforeEach(() => {
  resetInstallPromptForTests()
  setStandalone(false)
})

afterEach(() => {
  delete window.matchMedia
})

describe('detectPlatform', () => {
  it('tells iOS Safari, other iOS browsers, Android and desktop apart', () => {
    expect(detectPlatform({ userAgent: IPHONE_SAFARI })).toBe('ios-safari')
    expect(detectPlatform({ userAgent: IPHONE_CHROME })).toBe('ios-other')
    expect(detectPlatform({ userAgent: ANDROID_CHROME })).toBe('android')
    expect(detectPlatform({ userAgent: DESKTOP_CHROME })).toBe('desktop')
  })

  it('treats iPadOS (reports as a touch Mac) as iOS', () => {
    expect(detectPlatform({ userAgent: 'Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 Version/17.4 Safari/605.1.15', platform: 'MacIntel', maxTouchPoints: 5 })).toBe('ios-safari')
    expect(detectPlatform({ userAgent: 'Macintosh Safari', platform: 'MacIntel', maxTouchPoints: 0 })).toBe('desktop')
  })
})

describe('isStandalone', () => {
  it('detects display-mode standalone and the iOS navigator.standalone flag', () => {
    expect(isStandalone()).toBe(false)
    setStandalone(true)
    expect(isStandalone()).toBe(true)
    setStandalone(false)
    expect(isStandalone({ matchMedia: () => ({ matches: false }), navigator: { standalone: true } })).toBe(true)
  })
})

describe('InstallApp', () => {
  it('Android: installs through the captured beforeinstallprompt event', async () => {
    setUserAgent(ANDROID_CHROME)
    initInstallPrompt()
    const event = fireInstallPrompt()
    expect(event.defaultPrevented).toBe(true)

    const onDone = vi.fn()
    render(<InstallApp onDone={onDone} />)
    await act(async () => { fireEvent.click(screen.getByRole('button', { name: 'Instalar' })) })

    expect(event.prompt).toHaveBeenCalledTimes(1)
    expect(onDone).toHaveBeenCalled()
  })

  it('Android without the event: shows the manual steps, no button', () => {
    setUserAgent(ANDROID_CHROME)
    initInstallPrompt()
    render(<InstallApp onDone={() => {}} />)
    expect(screen.queryByRole('button', { name: 'Instalar' })).toBeNull()
    expect(screen.getByText(/Instalar aplicación/)).toBeInTheDocument()
  })

  it('iOS Safari: shows the Share steps and no install button', () => {
    setUserAgent(IPHONE_SAFARI)
    render(<InstallApp onDone={() => {}} />)
    expect(screen.getByText(/Añadir a pantalla de inicio/)).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Instalar' })).toBeNull()
    expect(screen.queryByText(/solo se puede instalar desde Safari/)).toBeNull()
  })

  it('iOS in another browser: asks to open Safari', () => {
    setUserAgent(IPHONE_CHROME)
    render(<InstallApp onDone={() => {}} />)
    expect(screen.getByText(/solo se puede instalar desde Safari/)).toBeInTheDocument()
  })

  it('desktop: points to the install icon of the address bar', () => {
    setUserAgent(DESKTOP_CHROME)
    render(<InstallApp onDone={() => {}} />)
    expect(screen.getByText(/icono de instalar/)).toBeInTheDocument()
  })
})

describe('InstallApp opened directly while standalone', () => {
  it('just says the app is installed: no steps, no button', () => {
    setStandalone(true)
    setUserAgent(IPHONE_SAFARI)
    render(<InstallApp onDone={() => {}} />)
    expect(screen.getByText('Ya estás usando la app instalada.')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Instalar' })).toBeNull()
    expect(screen.queryByText(/Añadir a pantalla de inicio/)).toBeNull()
  })
})

describe('Settings entry', () => {
  it('opens its own screen from the Instalar app row, no sheet', () => {
    setUserAgent(IPHONE_SAFARI)
    render(<MemoryRouter initialEntries={['/settings']}>
      <Routes>
        <Route path="/settings" element={<SettingsMenu />} />
        <Route path="/settings/install" element={<p>pantalla instalar</p>} />
      </Routes>
    </MemoryRouter>)
    expect(screen.queryByRole('dialog')).toBeNull()
    fireEvent.click(screen.getByText('Instalar app'))
    expect(screen.getByText('pantalla instalar')).toBeInTheDocument()
    expect(screen.queryByRole('dialog')).toBeNull()
  })

  it('lives in its own Aplicación section, not under Moderación', () => {
    render(<MemoryRouter><SettingsMenu /></MemoryRouter>)
    const section = screen.getByRole('heading', { name: 'Aplicación' }).parentElement
    expect(section).toContainElement(screen.getByText('Instalar app'))
  })

  it('is hidden once the app runs standalone', () => {
    setStandalone(true)
    render(<MemoryRouter><SettingsMenu /></MemoryRouter>)
    expect(screen.queryByText('Instalar app')).toBeNull()
  })

  it('disappears after the appinstalled event', () => {
    initInstallPrompt()
    render(<MemoryRouter><SettingsMenu /></MemoryRouter>)
    expect(screen.getByText('Instalar app')).toBeInTheDocument()
    act(() => { window.dispatchEvent(new Event('appinstalled')) })
    expect(screen.queryByText('Instalar app')).toBeNull()
  })
})

describe('useVisualViewport', () => {
  function mockViewport(height) {
    const listeners = {}
    const vv = {
      height,
      offsetTop: 0,
      addEventListener: (type, fn) => { listeners[type] = fn },
      removeEventListener: vi.fn(),
    }
    Object.defineProperty(window, 'visualViewport', { value: vv, configurable: true })
    return { vv, resize: (h) => { vv.height = h; act(() => listeners.resize()) } }
  }

  afterEach(() => { delete window.visualViewport })

  it('publishes the visible height and flags the open keyboard', () => {
    const { vv, resize } = mockViewport(window.innerHeight)
    const { unmount } = renderHook(() => useVisualViewport(true))
    const root = document.documentElement
    expect(root.dataset.keyboard).toBeUndefined()

    resize(window.innerHeight - 300)
    expect(root.style.getPropertyValue('--vv-height')).toBe(`${window.innerHeight - 300}px`)
    expect(root.dataset.keyboard).toBe('open')

    vv.offsetTop = 40
    resize(window.innerHeight - 300)
    expect(root.style.getPropertyValue('--vv-offset-top')).toBe('40px')

    unmount()
    expect(root.style.getPropertyValue('--vv-height')).toBe('')
    expect(root.style.getPropertyValue('--vv-offset-top')).toBe('')
    expect(root.dataset.keyboard).toBeUndefined()
  })

  it('does nothing while inactive', () => {
    mockViewport(100)
    renderHook(() => useVisualViewport(false))
    expect(document.documentElement.style.getPropertyValue('--vv-height')).toBe('')
  })
})
