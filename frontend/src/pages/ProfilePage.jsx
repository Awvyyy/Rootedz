import { useQuery } from '@tanstack/react-query'
import { Flag, Heart, MessageSquareText } from 'lucide-react'
import { Link, useParams } from 'react-router-dom'
import { usersApi } from '../api/users'
import { useAuth } from '../auth/context'
import { Avatar } from '../components/ui/Avatar'
import { ErrorState, PageLoader } from '../components/ui/States'
import { sameUsername } from '../utils/identity'

export function ProfilePage() {
  const { username } = useParams()
  const auth = useAuth()
  const userQuery = useQuery({
    queryKey: ['user', username],
    queryFn: ({ signal }) => usersApi.get(username, signal),
  })

  if (userQuery.isPending) return <PageLoader label="Opening profile" />
  if (userQuery.isError) return <ErrorState error={userQuery.error} />

  const user = userQuery.data
  const isCurrentUser = sameUsername(auth.user?.username, user.username)
  const helpfulMarks = user.helpfulMarks ?? user.commends ?? 0
  const commentsCount = user.commentsCount ?? user.messages ?? 0

  return (
    <section className="profile-page">
      <header className="profile-header">
        <Avatar username={user.username} src={user.photoUrl} size="large" />
        <div>
          <p className="eyebrow">Rootedz member</p>
          <h1>{user.username}</h1>
          <span className="profile-country">
            <Flag size={15} aria-hidden="true" />
            {user.countryCode === 'ZZ' ? 'Location unavailable' : user.countryCode}
          </span>
        </div>
        {isCurrentUser && (
          <Link className="button button--quiet" to="/settings">
            Edit profile
          </Link>
        )}
      </header>

      <div className="profile-stats">
        <div>
          <Heart aria-hidden="true" />
          <strong>{helpfulMarks}</strong>
          <span>helpful marks</span>
        </div>
        <div>
          <MessageSquareText aria-hidden="true" />
          <strong>{commentsCount}</strong>
          <span>comments</span>
        </div>
      </div>
    </section>
  )
}
