import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import AdminFeedbackScreen from './AdminFeedbackScreen.jsx'
import * as feedbackService from '../../features/admin/services/feedback.service.js'
import * as service from '../../features/admin/services/admin.service.js'

vi.mock('../../features/admin/services/admin.service.js', () => ({
  getAdminReportsRequest: vi.fn(),
  getAdminInvitesRequest: vi.fn(),
}))
vi.mock('../../features/admin/services/feedback.service.js', () => ({
  getAdminFeedbackRequest: vi.fn(),
  markFeedbackSeenRequest: vi.fn(),
}))

const item = (over = {}) => ({
  id: 'f1',
  category: 'BUG',
  message: 'No carga el mapa',
  pageUrl: '/events',
  userAgent: 'Mozilla/5.0 (iPhone)',
  status: 'NEW',
  createdAt: '2026-11-02T10:00:00Z',
  author: 'ana',
  ...over,
})
const page = (items, nextBefore = null) => ({ items, hasMore: Boolean(nextBefore), nextBefore })

const open = () => render(
  <MemoryRouter initialEntries={['/admin/feedback']}>
    <Routes><Route path="/admin/feedback" element={<AdminFeedbackScreen />} /></Routes>
  </MemoryRouter>,
)

describe('Admin feedback screen (T25d, T29af)', () => {
  beforeEach(() => {
    vi.resetAllMocks()
    service.getAdminReportsRequest.mockResolvedValue(page([]))
    service.getAdminInvitesRequest.mockRejectedValue(Object.assign(new Error('x'), { status: 403 }))
  })

  it('is available to a moderator and lists the new feedback first', async () => {
    feedbackService.getAdminFeedbackRequest.mockResolvedValue(page([item()]))
    open()

    expect(await screen.findByText('No carga el mapa')).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Feedback' })).toBeInTheDocument()
    expect(screen.getByText(/@ana/)).toBeInTheDocument()
    expect(feedbackService.getAdminFeedbackRequest).toHaveBeenLastCalledWith({ status: 'NEW', before: undefined })
  })

  it('renders the message as plain text, never as HTML', async () => {
    feedbackService.getAdminFeedbackRequest.mockResolvedValue(page([item({ message: '<img src=x onerror=alert(1)> hola' })]))
    const { container } = open()

    expect(await screen.findByText('<img src=x onerror=alert(1)> hola')).toBeInTheDocument()
    expect(container.querySelector('img')).toBeNull()
  })

  it('marks one as seen', async () => {
    feedbackService.getAdminFeedbackRequest.mockResolvedValue(page([item()]))
    feedbackService.markFeedbackSeenRequest.mockResolvedValue()
    open()

    fireEvent.click(await screen.findByRole('button', { name: 'Marcar como visto' }))
    await waitFor(() => expect(feedbackService.markFeedbackSeenRequest).toHaveBeenCalledWith('f1'))
    expect(await screen.findByText('Visto')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Marcar como visto' })).toBeNull()
  })

  it('filters, paginates with the cursor and shows the empty state', async () => {
    feedbackService.getAdminFeedbackRequest
      .mockResolvedValueOnce(page([item()], 'c1'))
      .mockResolvedValueOnce(page([item({ id: 'f2', message: 'Otro' })]))
      .mockResolvedValueOnce(page([]))
    open()

    fireEvent.click(await screen.findByRole('button', { name: 'Cargar más' }))
    expect(await screen.findByText('Otro')).toBeInTheDocument()
    expect(feedbackService.getAdminFeedbackRequest).toHaveBeenLastCalledWith({ status: 'NEW', before: 'c1' })

    fireEvent.click(screen.getByRole('tab', { name: 'Vistos' }))
    expect(await screen.findByText('No hay comentarios aquí')).toBeInTheDocument()
    expect(feedbackService.getAdminFeedbackRequest).toHaveBeenLastCalledWith({ status: 'SEEN', before: undefined })
  })

  it('drops the previous tab list and cursor when switching tabs, even if the new one fails (BUG-213)', async () => {
    feedbackService.getAdminFeedbackRequest
      .mockResolvedValueOnce(page([item()], 'c1'))
      .mockRejectedValueOnce(new Error('offline'))
    open()
    expect(await screen.findByText('No carga el mapa')).toBeInTheDocument()

    fireEvent.click(screen.getByRole('tab', { name: 'Vistos' }))
    expect(await screen.findByRole('alert')).toBeInTheDocument()
    expect(screen.queryByText('No carga el mapa')).toBeNull()
    expect(screen.queryByRole('button', { name: 'Cargar más' })).toBeNull()
  })

  it('shows an inline error and retries', async () => {
    feedbackService.getAdminFeedbackRequest.mockRejectedValueOnce(new Error('boom')).mockResolvedValueOnce(page([item()]))
    open()
    expect(await screen.findByRole('alert')).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Reintentar' }))
    expect(await screen.findByText('No carga el mapa')).toBeInTheDocument()
  })
})
