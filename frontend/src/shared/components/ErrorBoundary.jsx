import { Component } from 'react'
import { FaExclamationTriangle } from 'react-icons/fa'
import Button from '../forms/Button.jsx'
import EmptyState from '../ui/EmptyState.jsx'
import { reportError } from '../../lib/sentry/errorReporting.js'
import './ErrorBoundary.css'

/**
 * Root error boundary (T27c): a render error shows a friendly screen instead of a blank page, and is reported to
 * Sentry when it is enabled (the report carries only the error type and stack, see lib/sentry/scrubber.js).
 * It sits outside the providers, so the screen uses no router, no session and no query cache.
 */
class ErrorBoundary extends Component {
  state = { hasError: false }

  static getDerivedStateFromError() {
    return { hasError: true }
  }

  componentDidCatch(error) {
    reportError(error)
  }

  handleReload = () => {
    window.location.reload()
  }

  render() {
    if (!this.state.hasError) return this.props.children
    if (this.props.fallback) return this.props.fallback

    return (
      <div className="error-boundary" role="alert">
        <EmptyState
          icon={<FaExclamationTriangle size={40} />}
          title="Algo ha fallado"
          description="Ha ocurrido un error inesperado. Recarga la página y, si vuelve a pasar, inténtalo de nuevo en un rato."
          action={<Button onClick={this.handleReload}>Recargar</Button>}
        />
      </div>
    )
  }
}

export default ErrorBoundary
