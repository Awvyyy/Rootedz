import { useQuery } from '@tanstack/react-query'
import { Compass, Plus } from 'lucide-react'
import { Link, NavLink } from 'react-router-dom'
import { rootsApi } from '../../api/roots'
import { useAuth } from '../../auth/context'

export function RootRail() {
  const auth = useAuth()
  const rootsQuery = useQuery({
    queryKey: ['roots', 'rail'],
    queryFn: ({ signal }) => rootsApi.list(0, 12, signal),
    staleTime: 30_000,
  })

  return (
    <aside className="root-rail" aria-label="Communities">
      <div className="rail-heading">
        <span>Roots</span>
        <span>{rootsQuery.data?.totalElements ?? '-'}</span>
      </div>

      <nav className="root-list">
        <NavLink className="root-link" to="/" end>
          <Compass size={17} aria-hidden="true" />
          <span>All posts</span>
        </NavLink>
        {rootsQuery.data?.roots?.slice(0, 12).map((root) => (
          <NavLink
            className="root-link"
            key={root.id ?? root.title}
            to={`/r/${encodeURIComponent(root.title)}`}
            title={root.description}
          >
            <span className="root-link__glyph" aria-hidden="true">
              {root.title.slice(0, 1).toUpperCase()}
            </span>
            <span className="root-link__title">{root.title}</span>
          </NavLink>
        ))}
      </nav>

      {auth.isAuthenticated && (
        <Link className="rail-create" to="/roots/new">
          <Plus size={16} aria-hidden="true" />
          Create Root
        </Link>
      )}
    </aside>
  )
}
