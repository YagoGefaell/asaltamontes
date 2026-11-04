import { useState } from 'react'
import { describe, expect, it, vi } from 'vitest'
import { fireEvent, render, screen } from '@testing-library/react'
import PopoverMenu, { OverflowMenu, PopoverMenuItem } from './PopoverMenu.jsx'
import { computeMenuPosition } from './popoverPosition.js'

function Menu({ onEdit = vi.fn(), onDelete = vi.fn(), ...props }) {
  return (
    <OverflowMenu menuLabel="Publicación" {...props}>
      <PopoverMenuItem onClick={onEdit}>Editar</PopoverMenuItem>
      <PopoverMenuItem disabled>Bloqueada</PopoverMenuItem>
      <PopoverMenuItem danger onClick={onDelete}>Eliminar</PopoverMenuItem>
    </OverflowMenu>
  )
}

describe('PopoverMenu', () => {
  it('opens from the ⋯ button with role menu, focuses the first item and marks the trigger', () => {
    render(<Menu />)
    const trigger = screen.getByRole('button', { name: 'Más opciones' })
    expect(trigger).toHaveAttribute('aria-haspopup', 'menu')
    expect(trigger).toHaveAttribute('aria-expanded', 'false')
    fireEvent.click(trigger)
    expect(screen.getByRole('menu', { name: 'Publicación' })).toBeInTheDocument()
    expect(trigger).toHaveAttribute('aria-expanded', 'true')
    expect(screen.getByRole('menuitem', { name: 'Editar' })).toHaveFocus()
    expect(screen.getByRole('menuitem', { name: 'Eliminar' })).toHaveClass('popover-menu__item--danger')
  })

  it('moves with the arrows (skipping disabled items, wrapping) and with Home and End', () => {
    render(<Menu />)
    fireEvent.click(screen.getByRole('button', { name: 'Más opciones' }))
    fireEvent.keyDown(document.activeElement, { key: 'ArrowDown' })
    expect(screen.getByRole('menuitem', { name: 'Eliminar' })).toHaveFocus()
    fireEvent.keyDown(document.activeElement, { key: 'ArrowDown' })
    expect(screen.getByRole('menuitem', { name: 'Editar' })).toHaveFocus()
    fireEvent.keyDown(document.activeElement, { key: 'ArrowUp' })
    expect(screen.getByRole('menuitem', { name: 'Eliminar' })).toHaveFocus()
    fireEvent.keyDown(document.activeElement, { key: 'Home' })
    expect(screen.getByRole('menuitem', { name: 'Editar' })).toHaveFocus()
    fireEvent.keyDown(document.activeElement, { key: 'End' })
    expect(screen.getByRole('menuitem', { name: 'Eliminar' })).toHaveFocus()
  })

  it('closes with Escape and gives the focus back to the button', () => {
    render(<Menu />)
    const trigger = screen.getByRole('button', { name: 'Más opciones' })
    fireEvent.click(trigger)
    fireEvent.keyDown(document.activeElement, { key: 'Escape' })
    expect(screen.queryByRole('menu')).toBeNull()
    expect(trigger).toHaveFocus()
  })

  it('closes when tapping outside, but not when tapping inside the menu', () => {
    render(<><Menu /><p>fuera</p></>)
    fireEvent.click(screen.getByRole('button', { name: 'Más opciones' }))
    fireEvent.pointerDown(screen.getByRole('menu'))
    expect(screen.getByRole('menu')).toBeInTheDocument()
    fireEvent.pointerDown(screen.getByText('fuera'))
    expect(screen.queryByRole('menu')).toBeNull()
  })

  it('toggles with its own button', () => {
    render(<Menu />)
    const trigger = screen.getByRole('button', { name: 'Más opciones' })
    fireEvent.click(trigger)
    fireEvent.pointerDown(trigger)
    fireEvent.click(trigger)
    expect(screen.queryByRole('menu')).toBeNull()
  })

  it('runs the action and closes on select', () => {
    const onDelete = vi.fn()
    render(<Menu onDelete={onDelete} />)
    fireEvent.click(screen.getByRole('button', { name: 'Más opciones' }))
    fireEvent.click(screen.getByRole('menuitem', { name: 'Eliminar' }))
    expect(onDelete).toHaveBeenCalledTimes(1)
    expect(screen.queryByRole('menu')).toBeNull()
  })

  it('stays open on select with closeOnSelect={false}', () => {
    const onEdit = vi.fn()
    function Controlled() {
      const [open, setOpen] = useState(false)
      return <Menu onEdit={onEdit} open={open} onOpenChange={setOpen} closeOnSelect={false} />
    }
    render(<Controlled />)
    fireEvent.click(screen.getByRole('button', { name: 'Más opciones' }))
    fireEvent.click(screen.getByRole('menuitem', { name: 'Editar' }))
    expect(onEdit).toHaveBeenCalled()
    expect(screen.getByRole('menu')).toBeInTheDocument()
  })

  it('opens at arbitrary coordinates (position / anchorRect) with no trigger button', () => {
    const onClose = vi.fn()
    const { rerender } = render(
      <PopoverMenu open label="Mensaje" position={{ x: 20, y: 30 }} onClose={onClose}>
        <PopoverMenuItem>Copiar texto</PopoverMenuItem>
      </PopoverMenu>,
    )
    expect(screen.getByRole('menu', { name: 'Mensaje' })).toBeInTheDocument()
    expect(screen.getByRole('menuitem', { name: 'Copiar texto' })).toHaveFocus()
    rerender(
      <PopoverMenu open label="Mensaje" anchorRect={{ x: 20, y: 30, width: 100, height: 40 }} onClose={onClose}>
        <PopoverMenuItem>Copiar texto</PopoverMenuItem>
      </PopoverMenu>,
    )
    fireEvent.keyDown(document.activeElement, { key: 'Escape' })
    expect(onClose).toHaveBeenCalled()
  })
})

describe('computeMenuPosition', () => {
  const viewport = { width: 360, height: 640 }
  const menu = { width: 200, height: 100 }

  it('aligns to the right edge of an anchor on the right half and stays inside the screen', () => {
    const pos = computeMenuPosition({ left: 320, top: 10, right: 352, bottom: 50 }, menu, viewport)
    expect(pos.left).toBe(152)
    expect(pos.top).toBe(54)
  })

  it('aligns to the left of an anchor on the left half and clamps to the margin', () => {
    expect(computeMenuPosition({ left: 2, top: 10, right: 30, bottom: 50 }, menu, viewport).left).toBe(8)
    expect(computeMenuPosition({ left: 100, top: 10, right: 100, bottom: 10 }, { width: 300, height: 100 }, viewport).left).toBe(52)
  })

  it('flips above when there is no room below', () => {
    const pos = computeMenuPosition({ left: 100, top: 600, right: 130, bottom: 630 }, menu, viewport)
    expect(pos.top).toBe(496)
  })
})
