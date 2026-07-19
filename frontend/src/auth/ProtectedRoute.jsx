import { Navigate, Outlet, useLocation } from 'react-router-dom'
import { useAuth } from './context'
import { PageLoader } from '../components/ui/States'

export function ProtectedRoute() {
  const auth = useAuth()
  const location = useLocation()

  if (auth.isLoading) return <PageLoader label="Checking your session" />

  if (!auth.isAuthenticated) {
    return <Navigate to="/login" replace state={{ from: location }} />
  }

  return <Outlet />
}
