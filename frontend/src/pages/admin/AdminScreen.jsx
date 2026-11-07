import useBack from '../../shared/hooks/useBack'
import PageHeader from '../../shared/ui/PageHeader.jsx'
import './Admin.css'

/** One moderation section on its own screen (T29af): its header, back to Settings, and its content. */
export default function AdminScreen({ title, actions = null, children }) {
  const goBack = useBack('/settings')
  return (
    <div className="admin-page">
      <PageHeader title={title} onBack={goBack} actions={actions} />
      {children}
    </div>
  )
}
