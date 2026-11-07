import { useState } from 'react'
import { FaPlus } from 'react-icons/fa'
import AdminInvites from './AdminInvites.jsx'
import AdminScreen from './AdminScreen.jsx'

export default function AdminInvitesScreen() {
  const [creating, setCreating] = useState(false)
  return (
    <AdminScreen
      title="Invitaciones"
      actions={(
        <button type="button" onClick={() => setCreating(true)} aria-label="Crear invitación" title="Crear invitación">
          <FaPlus aria-hidden="true" />
        </button>
      )}
    >
      <AdminInvites creating={creating} onCloseCreator={() => setCreating(false)} />
    </AdminScreen>
  )
}
