import { AlertCircle, LoaderCircle } from 'lucide-react'

export function PageLoader({ label = 'Loading' }) {
  return (
    <div className="state-block" role="status" aria-live="polite">
      <LoaderCircle className="spin" aria-hidden="true" />
      <span>{label}…</span>
    </div>
  )
}

export function ErrorState({ error, onRetry }) {
  return (
    <div className="state-block state-block--error" role="alert">
      <AlertCircle aria-hidden="true" />
      <div>
        <strong>Could not load the data</strong>
        <p>{error?.message || 'Try again in a few seconds.'}</p>
        {onRetry && (
          <button className="text-button" type="button" onClick={onRetry}>
            Retry
          </button>
        )}
      </div>
    </div>
  )
}

export function EmptyState({ title, description, action }) {
  return (
    <div className="empty-state">
      <span className="empty-state__line" aria-hidden="true" />
      <h2>{title}</h2>
      <p>{description}</p>
      {action}
    </div>
  )
}
