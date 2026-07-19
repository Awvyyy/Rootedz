import { ArrowLeft } from 'lucide-react'
import { Link } from 'react-router-dom'

export function NotFoundPage() {
  return (
    <section className="not-found-page">
      <span>404</span>
      <p className="eyebrow">The trail ends here</p>
      <h1>This page does not exist</h1>
      <p>The Root or Branch may have been deleted, or the address may be incorrect.</p>
      <Link className="button button--primary" to="/">
        <ArrowLeft size={16} aria-hidden="true" />
        Back to feed
      </Link>
    </section>
  )
}
