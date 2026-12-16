import { useState } from 'react'
import BottomSheet from '../../../shared/ui/BottomSheet.jsx'
import { Chip, ChipRow } from '../../../shared/ui/Chip.jsx'
import Button from '../../../shared/forms/Button.jsx'
import FormError from '../../../shared/forms/FormError.jsx'
import Input from '../../../shared/forms/Input.jsx'
import { sendEventNoticeRequest } from '../services/events.service.js'
import { NOTICE_TEMPLATES } from '../utils/eventNotice.js'
import './EventNoticeSheet.css'

// T88: «Avisar a las apuntadas». The notice goes to the chat of the event and, as a push, to the people going.
export default function EventNoticeSheet({ event, open, onClose, onSent }) {
  const [template, setTemplate] = useState(null)
  const [note, setNote] = useState('')
  const [sending, setSending] = useState(false)
  const [error, setError] = useState('')

  const close = () => {
    if (sending) return
    setError('')
    onClose()
  }

  const send = async () => {
    setSending(true)
    setError('')
    try {
      await sendEventNoticeRequest(event.id, template, note)
      setTemplate(null)
      setNote('')
      onSent?.()
    } catch (err) {
      setError(err.message)
    } finally {
      setSending(false)
    }
  }

  return (
    <BottomSheet
      open={open}
      title="Avisar a las apuntadas"
      onClose={close}
      footer={(
        <>
          <FormError message={error} />
          <Button loading={sending} disabled={!template || sending} onClick={send}>Enviar aviso</Button>
          <Button variant="ghost" onClick={close}>Cancelar</Button>
        </>
      )}
    >
      <ChipRow label="Aviso" className="event-notice__templates">
        {NOTICE_TEMPLATES.map((t) => (
          <Chip key={t.value} selected={template === t.value} onClick={() => setTemplate(t.value)}>{t.label}</Chip>
        ))}
      </ChipRow>
      <Input
        label="Detalle (opcional)"
        maxLength={200}
        value={note}
        onChange={(e) => setNote(e.target.value)}
        placeholder="Nos vemos en la fuente"
      />
    </BottomSheet>
  )
}
