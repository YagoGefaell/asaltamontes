import { fireEvent, render, screen } from '@testing-library/react'
import { useState } from 'react'
import { describe, expect, it, vi } from 'vitest'
import BottomSheet from './BottomSheet.jsx'
import ConfirmSheet from './ConfirmSheet.jsx'
import { Chip, ChipRow } from './Chip.jsx'
import PageHeader from './PageHeader.jsx'
import Tabs from './Tabs.jsx'

describe('PageHeader', () => {
  it('renders the title, the actions and a back button only when asked', () => {
    const onBack = vi.fn()
    const { rerender } = render(<PageHeader title="Quedadas" actions={<button>Buscar</button>} />)
    expect(screen.getByRole('heading', { name: 'Quedadas' })).toBeTruthy()
    expect(screen.getByRole('button', { name: 'Buscar' })).toBeTruthy()
    expect(screen.queryByRole('button', { name: 'Volver atrás' })).toBeNull()

    rerender(<PageHeader title="Quedadas" onBack={onBack} />)
    fireEvent.click(screen.getByRole('button', { name: 'Volver atrás' }))
    expect(onBack).toHaveBeenCalledTimes(1)
  })

  it('takes a custom back label and can disable it while saving', () => {
    const onBack = vi.fn()
    const { rerender } = render(<PageHeader title="Crear grupo" onBack={onBack} backLabel="Volver a contactos" />)
    fireEvent.click(screen.getByRole('button', { name: 'Volver a contactos' }))
    expect(onBack).toHaveBeenCalledTimes(1)

    rerender(<PageHeader title="Crear grupo" onBack={onBack} backLabel="Volver a contactos" backDisabled />)
    expect(screen.getByRole('button', { name: 'Volver a contactos' })).toBeDisabled()
  })

  it('renders custom content instead of the title heading', () => {
    render(<PageHeader><span>Lucía · En línea</span></PageHeader>)
    expect(screen.getByText('Lucía · En línea')).toBeTruthy()
    expect(screen.queryByRole('heading')).toBeNull()
  })
})

describe('Tabs', () => {
  const tabs = [
    { id: 'all', label: 'Todo' },
    { id: 'people', label: 'Personas' },
    { id: 'events', label: 'Quedadas' },
  ]

  function Harness() {
    const [value, setValue] = useState('all')
    return <Tabs tabs={tabs} value={value} onChange={setValue} label="Resultados" />
  }

  it('marks the active tab and changes on click', () => {
    render(<Harness />)
    expect(screen.getByRole('tab', { name: 'Todo' })).toHaveAttribute('aria-selected', 'true')
    fireEvent.click(screen.getByRole('tab', { name: 'Personas' }))
    expect(screen.getByRole('tab', { name: 'Personas' })).toHaveAttribute('aria-selected', 'true')
    expect(screen.getByRole('tab', { name: 'Todo' })).toHaveAttribute('aria-selected', 'false')
  })

  it('moves with the arrow keys, wrapping around', () => {
    render(<Harness />)
    const list = screen.getByRole('tablist', { name: 'Resultados' })
    fireEvent.keyDown(list, { key: 'ArrowRight' })
    expect(screen.getByRole('tab', { name: 'Personas' })).toHaveAttribute('aria-selected', 'true')
    fireEvent.keyDown(list, { key: 'ArrowLeft' })
    fireEvent.keyDown(list, { key: 'ArrowLeft' })
    expect(screen.getByRole('tab', { name: 'Quedadas' })).toHaveAttribute('aria-selected', 'true')
  })

  it('scrolls the row horizontally to bring the active tab into view', () => {
    const box = (left, right) => () => ({ left, right, top: 0, bottom: 40, width: right - left, height: 40 })
    const rect = vi.spyOn(HTMLElement.prototype, 'getBoundingClientRect').mockImplementation(function () {
      if (this.getAttribute('role') === 'tablist') return box(0, 390)()
      const at = { Todo: [0, 100], Personas: [100, 300], Quedadas: [450, 600] }[this.textContent] ?? [0, 0]
      return box(...at)()
    })
    try {
      const { rerender } = render(<Tabs tabs={tabs} value="events" label="Resultados" />)
      const list = screen.getByRole('tablist', { name: 'Resultados' })
      expect(list.scrollLeft).toBe(210)
      rerender(<Tabs tabs={tabs} value="people" label="Resultados" />)
      expect(list.scrollLeft).toBe(210)
    } finally {
      rect.mockRestore()
    }
  })
})

describe('Chip', () => {
  it('toggles aria-pressed and calls onClick', () => {
    const onClick = vi.fn()
    render(
      <ChipRow label="Filtros">
        <Chip selected onClick={onClick}>Hoy</Chip>
        <Chip>Este finde</Chip>
      </ChipRow>,
    )
    expect(screen.getByRole('group', { name: 'Filtros' })).toBeTruthy()
    expect(screen.getByRole('button', { name: 'Hoy' })).toHaveAttribute('aria-pressed', 'true')
    expect(screen.getByRole('button', { name: 'Este finde' })).toHaveAttribute('aria-pressed', 'false')
    fireEvent.click(screen.getByRole('button', { name: 'Hoy' }))
    expect(onClick).toHaveBeenCalledTimes(1)
  })
})

describe('BottomSheet', () => {
  it('renders nothing when closed', () => {
    render(<BottomSheet open={false} title="Filtros" onClose={() => {}}>x</BottomSheet>)
    expect(screen.queryByRole('dialog')).toBeNull()
  })

  it('is a labelled modal dialog, closes on Escape and returns focus', () => {
    const onClose = vi.fn()
    function Harness() {
      const [open, setOpen] = useState(false)
      return (
        <>
          <button onClick={() => setOpen(true)}>Abrir</button>
          <BottomSheet open={open} title="Filtros" onClose={() => { onClose(); setOpen(false) }}>
            <button>Aplicar</button>
          </BottomSheet>
        </>
      )
    }
    render(<Harness />)
    const opener = screen.getByRole('button', { name: 'Abrir' })
    opener.focus()
    fireEvent.click(opener)
    const dialog = screen.getByRole('dialog', { name: 'Filtros' })
    expect(dialog).toHaveAttribute('aria-modal', 'true')
    expect(dialog).toHaveFocus()

    fireEvent.keyDown(document, { key: 'Escape' })
    expect(onClose).toHaveBeenCalledTimes(1)
    expect(screen.queryByRole('dialog')).toBeNull()
    expect(opener).toHaveFocus()
  })

  it('traps focus with Tab', () => {
    render(
      <BottomSheet open title="Filtros" onClose={() => {}} draggable={false}>
        <button>Uno</button>
        <button>Dos</button>
      </BottomSheet>,
    )
    const [uno, dos] = [screen.getByRole('button', { name: 'Uno' }), screen.getByRole('button', { name: 'Dos' })]
    dos.focus()
    fireEvent.keyDown(document, { key: 'Tab' })
    expect(uno).toHaveFocus()
    fireEvent.keyDown(document, { key: 'Tab', shiftKey: true })
    expect(dos).toHaveFocus()
  })

  it('focuses the sheet itself by default and the first field only when asked', () => {
    const { unmount } = render(
      <BottomSheet open title="Comentarios" onClose={() => {}}>
        <textarea aria-label="Comentario" />
      </BottomSheet>,
    )
    expect(screen.getByRole('dialog')).toHaveFocus()
    expect(screen.getByLabelText('Comentario')).not.toHaveFocus()
    unmount()

    render(
      <BottomSheet open title="Formulario" initialFocus="field" onClose={() => {}}>
        <textarea aria-label="Comentario" />
      </BottomSheet>,
    )
    expect(screen.getByLabelText('Comentario')).toHaveFocus()
  })

  describe('swipe down to close', () => {
    const touch = (y) => ({ touches: [{ clientY: y }], changedTouches: [{ clientY: y }] })
    const swipe = (el, from, to) => {
      fireEvent.touchStart(el, touch(from))
      fireEvent.touchMove(el, touch(to))
      fireEvent.touchEnd(el, { touches: [], changedTouches: [{ clientY: to }] })
    }
    const setup = (onClose, extra = {}) => {
      render(
        <BottomSheet open title="Comentarios" onClose={onClose} {...extra}>
          <div data-testid="scroll"><p>uno</p><textarea aria-label="Comentario" /></div>
        </BottomSheet>,
      )
      return screen.getByRole('dialog')
    }

    it('closes from the header and from the content when it is at the top', () => {
      const onClose = vi.fn()
      setup(onClose)
      swipe(screen.getByText('Comentarios'), 100, 260)
      expect(onClose).toHaveBeenCalledTimes(1)
      swipe(screen.getByText('uno'), 100, 260)
      expect(onClose).toHaveBeenCalledTimes(2)
    })

    it('springs back when the swipe does not reach the threshold', () => {
      const onClose = vi.fn()
      const dialog = setup(onClose)
      const header = screen.getByText('Comentarios')
      fireEvent.touchStart(header, touch(100))
      fireEvent.touchMove(header, touch(130))
      expect(dialog.style.transform).toMatch(/translateY\(/)
      fireEvent.touchEnd(header, { touches: [], changedTouches: [{ clientY: 130 }] })
      expect(onClose).not.toHaveBeenCalled()
      expect(dialog.style.transform).toBe('')
    })

    it('does not close when the content is scrolled, nor from a text field', () => {
      const onClose = vi.fn()
      setup(onClose)
      const scroll = screen.getByTestId('scroll')
      scroll.scrollTop = 40
      swipe(screen.getByText('uno'), 100, 300)
      expect(onClose).not.toHaveBeenCalled()
      scroll.scrollTop = 0
      swipe(screen.getByLabelText('Comentario'), 100, 300)
      expect(onClose).not.toHaveBeenCalled()
    })

    it('ignores upward swipes and non draggable sheets', () => {
      const onClose = vi.fn()
      setup(onClose)
      swipe(screen.getByText('uno'), 300, 100)
      expect(onClose).not.toHaveBeenCalled()
    })

    it('does nothing when draggable is false', () => {
      const onClose = vi.fn()
      setup(onClose, { draggable: false })
      swipe(screen.getByText('uno'), 100, 300)
      expect(onClose).not.toHaveBeenCalled()
    })
  })

  it('closes when the handle is dragged down far enough, not for a short drag', () => {
    const onClose = vi.fn()
    render(<BottomSheet open title="Filtros" onClose={onClose}>x</BottomSheet>)
    const handle = screen.getByTestId('bottom-sheet-handle')
    fireEvent.pointerDown(handle, { clientY: 100, pointerId: 1 })
    fireEvent.pointerMove(handle, { clientY: 140, pointerId: 1 })
    fireEvent.pointerUp(handle, { pointerId: 1 })
    expect(onClose).not.toHaveBeenCalled()

    fireEvent.pointerDown(handle, { clientY: 100, pointerId: 1 })
    fireEvent.pointerMove(handle, { clientY: 260, pointerId: 1 })
    fireEvent.pointerUp(handle, { pointerId: 1 })
    expect(onClose).toHaveBeenCalledTimes(1)
  })

  it('has no handle when draggable is off', () => {
    render(<BottomSheet open title="Filtros" onClose={() => {}} draggable={false}>x</BottomSheet>)
    expect(screen.queryByTestId('bottom-sheet-handle')).toBeNull()
  })
})

describe('ConfirmSheet', () => {
  it('confirms and cancels through its buttons', () => {
    const onConfirm = vi.fn()
    const onCancel = vi.fn()
    render(
      <ConfirmSheet open title="Expulsar" message="¿Seguro?" confirmLabel="Expulsar" destructive
        onConfirm={onConfirm} onCancel={onCancel} />,
    )
    expect(screen.getByRole('dialog', { name: 'Expulsar' })).toBeTruthy()
    expect(screen.getByText('¿Seguro?')).toBeTruthy()
    fireEvent.click(screen.getByRole('button', { name: 'Expulsar' }))
    expect(onConfirm).toHaveBeenCalledTimes(1)
    fireEvent.click(screen.getByRole('button', { name: 'Cancelar' }))
    expect(onCancel).toHaveBeenCalledTimes(1)
  })

  it('shows the failure inside the sheet', () => {
    render(<ConfirmSheet open title="Borrar" message="x" error="No se pudo borrar" onConfirm={() => {}} onCancel={() => {}} />)
    expect(screen.getByText('No se pudo borrar')).toBeTruthy()
  })
})
