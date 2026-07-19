import { Image as ImageIcon, MessageSquare } from 'lucide-react'
import { Link } from 'react-router-dom'
import { formatRelativeDate, splitTags } from '../utils/format'
import { BranchLikeButton } from './BranchLikeButton'
import { Avatar } from './ui/Avatar'

export function BranchCard({ branch }) {
  const tags = splitTags(branch.tags)

  return (
    <article className="branch-card">
      <div className="branch-card__meta">
        <Avatar username={branch.authorName} size="small" />
        <Link to={`/u/${encodeURIComponent(branch.authorName)}`}>
          {branch.authorName}
        </Link>
        <span aria-hidden="true">·</span>
        <time dateTime={branch.createdAt}>
          {formatRelativeDate(branch.createdAt)}
        </time>
        {branch.rootTitle && (
          <>
            <span aria-hidden="true">·</span>
            <Link to={`/r/${encodeURIComponent(branch.rootTitle)}`}>
              r/{branch.rootTitle}
            </Link>
          </>
        )}
      </div>

      <Link className="branch-card__title" to={`/b/${branch.id}`}>
        <h2>{branch.title}</h2>
      </Link>
      <p className="branch-card__excerpt">{branch.description}</p>

      {branch.containsPhoto && branch.photoUrl && (
        <Link className="branch-card__media" to={`/b/${branch.id}`}>
          <img src={branch.photoUrl} alt="Post illustration" />
        </Link>
      )}

      {tags.length > 0 && (
        <ul className="tag-list" aria-label="Tags">
          {tags.map((tag) => (
            <li key={tag}>#{tag}</li>
          ))}
        </ul>
      )}

      <div className="branch-card__stats">
        <Link to={`/b/${branch.id}#leaves`}>
          <MessageSquare size={16} aria-hidden="true" />
          {branch.commentsCount} {branch.commentsCount === 1 ? 'reply' : 'replies'}
        </Link>
        <BranchLikeButton branch={branch} />
        {branch.containsPhoto && (
          <span>
            <ImageIcon size={16} aria-hidden="true" />
            photo
          </span>
        )}
      </div>
    </article>
  )
}
