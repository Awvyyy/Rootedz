import { useEffect, useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import { CheckCircle2, MailX } from 'lucide-react'
import { Link, useSearchParams } from 'react-router-dom'
import { authApi } from '../api/auth'
import { PageLoader } from '../components/ui/States'

export function VerifyPage() {
  const [searchParams] = useSearchParams()
  const [token] = useState(() => searchParams.get('token'))

  useEffect(() => {
    const cleanUrl = new URL(window.location.href)
    if (!token || !cleanUrl.searchParams.has('token')) return

    cleanUrl.searchParams.delete('token')
    window.history.replaceState(
      window.history.state,
      '',
      `${cleanUrl.pathname}${cleanUrl.search}${cleanUrl.hash}`,
    )
  }, [token])

  const verificationQuery = useQuery({
    queryKey: ['verify-email', token],
    queryFn: ({ signal }) => authApi.verifyEmail(token, signal),
    enabled: Boolean(token),
    retry: false,
  })

  if (!token) {
    return (
      <section className="success-page success-page--error">
        <MailX aria-hidden="true" />
        <h1>The verification link is missing a token</h1>
        <p>Open the full link from your verification email.</p>
        <Link className="button button--quiet" to="/">
          Back to home
        </Link>
      </section>
    )
  }

  if (verificationQuery.isPending) {
    return <PageLoader label="Verifying email" />
  }

  if (verificationQuery.isError) {
    return (
      <section className="success-page success-page--error">
        <MailX aria-hidden="true" />
        <h1>We could not verify your email</h1>
        <p>{verificationQuery.error.message}</p>
        <Link className="button button--quiet" to="/login">
          Go to sign in
        </Link>
      </section>
    )
  }

  return (
    <section className="success-page">
      <CheckCircle2 aria-hidden="true" />
      <p className="eyebrow">Done</p>
      <h1>Email verified</h1>
      <p>You can now publish, comment, and like Branches and Leaves.</p>
      <Link className="button button--primary" to="/login">
        Sign in to Rootedz
      </Link>
    </section>
  )
}
