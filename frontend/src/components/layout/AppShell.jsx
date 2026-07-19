import { MailWarning } from 'lucide-react'
import { Outlet } from 'react-router-dom'
import { useAuth } from '../../auth/context'
import { ContextRail } from './ContextRail'
import { Header } from './Header'
import { RootRail } from './RootRail'

export function AppShell() {
  const auth = useAuth()

  return (
    <>
      <Header />
      {auth.user && !auth.user.emailVerified && (
        <div className="verification-banner" role="status">
          <MailWarning size={18} aria-hidden="true" />
          Verify your email using the link we sent you to create Roots, Branches, and Leaves.
        </div>
      )}
      <div className="app-grid">
        <RootRail />
        <main id="main-content" className="main-column">
          <Outlet />
        </main>
        <ContextRail />
      </div>
    </>
  )
}
