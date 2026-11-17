import { useAuth } from '../../features/auth/hooks/useAuth.js'
import useBack from '../../shared/hooks/useBack'
import PageHeader from '../../shared/ui/PageHeader.jsx'
import './Admin.css'
import './AdminTiles.css'

/** One moderation section on its own screen (T29af): its header, back to Settings, and its content. */
export default function AdminScreen({ title, actions = null, children }) {
  const goBack = useBack('/settings')
  // The administration account (T45b) already has its header and section tabs (StaffLayout)
  const { isStaffAccount } = useAuth()
  return (
    <div className="admin-page">
      {!isStaffAccount && <PageHeader title={title} onBack={goBack} actions={actions} />}
      {isStaffAccount && actions && <div className="page-header__actions admin-staff-actions">{actions}</div>}
      {children}
    </div>
  )
}
