import { LogIn, LogOut, Menu, Plus, Settings } from 'lucide-react'
import { Link, NavLink } from 'react-router-dom'
import { useAuth } from '../../auth/context'
import { Avatar } from '../ui/Avatar'

export function Header() {
  const auth = useAuth()

  return (
    <header className="site-header">
      <a className="skip-link" href="#main-content">
        Skip to content
      </a>
      <div className="site-header__inner">
        <Link className="brand" to="/" aria-label="Rootedz - home">
          <span className="brand__word">Rootedz</span>
        </Link>

        <nav className="primary-nav" aria-label="Primary navigation">
          <NavLink to="/" end>
            Feed
          </NavLink>
          {auth.isAuthenticated && (
            <NavLink to="/roots/new">
              <Plus size={16} aria-hidden="true" />
              New Root
            </NavLink>
          )}
        </nav>

        <div className="site-header__account">
          {auth.isAuthenticated ? (
            <details className="account-menu">
              <summary aria-label="Open account menu">
                <Avatar
                  username={auth.user?.username}
                  src={auth.user?.profilePictureUrl}
                  size="small"
                />
                <span>{auth.user?.username || 'Account'}</span>
                <Menu size={16} aria-hidden="true" />
              </summary>
              <div className="account-menu__panel">
                {auth.user?.username && (
                  <Link to={`/u/${encodeURIComponent(auth.user.username)}`}>
                    Profile
                  </Link>
                )}
                <Link to="/settings">
                  <Settings size={15} aria-hidden="true" />
                  Settings
                </Link>
                <button type="button" onClick={auth.logout}>
                  <LogOut size={15} aria-hidden="true" />
                  Sign out
                </button>
              </div>
            </details>
          ) : (
            <div className="guest-actions">
              <Link className="button button--quiet" to="/login">
                <LogIn size={16} aria-hidden="true" />
                Sign in
              </Link>
              <Link className="button button--primary" to="/register">
                Sign up
              </Link>
            </div>
          )}
        </div>
      </div>
    </header>
  )
}
