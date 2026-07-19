import { useState } from 'react'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { Edit3, Heart, Trash2 } from 'lucide-react'
import { Link } from 'react-router-dom'
import { leavesApi } from '../api/leaves'
import { useAuth } from '../auth/context'
import { formatRelativeDate } from '../utils/format'
import { sameUsername } from '../utils/identity'
import { Avatar } from './ui/Avatar'
import { ConfirmDialog } from './ui/ConfirmDialog'
import { Field } from './ui/Field'

export function LeafItem({ leaf, branchId }) {
  const auth = useAuth()
  const queryClient = useQueryClient()
  const [editing, setEditing] = useState(false)
  const [commentary, setCommentary] = useState(leaf.commentary)
  const [confirmDelete, setConfirmDelete] = useState(false)

  const invalidateDiscussion = ({ profileCounters = false } = {}) => {
    queryClient.invalidateQueries({ queryKey: ['leaves', branchId] })
    queryClient.invalidateQueries({ queryKey: ['branch', String(branchId)] })
    queryClient.invalidateQueries({ queryKey: ['branches'] })
    if (profileCounters) {
      queryClient.invalidateQueries({ queryKey: ['user'] })
      queryClient.invalidateQueries({ queryKey: ['current-user'] })
    }
  }

  const updateMutation = useMutation({
    mutationFn: () =>
      leavesApi.update(
        leaf.id,
        { branchId: Number(branchId), commentary: commentary.trim() },
        auth.token,
      ),
    onSuccess: () => {
      invalidateDiscussion()
      setEditing(false)
    },
  })

  const deleteMutation = useMutation({
    mutationFn: () => leavesApi.remove(leaf.id, auth.token),
    onSuccess: () => {
      setConfirmDelete(false)
      invalidateDiscussion({ profileCounters: true })
    },
  })

  const likeMutation = useMutation({
    mutationFn: () =>
      leaf.likedByCurrentUser
        ? leavesApi.unlike(leaf.id, auth.token)
        : leavesApi.like(leaf.id, auth.token),
    onMutate: async () => {
      await queryClient.cancelQueries({ queryKey: ['leaves', branchId] })
      const queries = queryClient.getQueriesData({ queryKey: ['leaves', branchId] })
      queries.forEach(([key, value]) => {
        const toggleLeaves = (data) => {
          if (data?.pages) {
            return {
              ...data,
              pages: data.pages.map(toggleLeaves),
            }
          }
          if (!data?.leaves) return data
          return {
            ...data,
            leaves: data.leaves.map((item) =>
            item.id === leaf.id
              ? {
                  ...item,
                  likedByCurrentUser: !item.likedByCurrentUser,
                  rating: Math.max(
                    0,
                    item.rating + (item.likedByCurrentUser ? -1 : 1),
                  ),
                }
              : item,
            ),
          }
        }
        queryClient.setQueryData(key, toggleLeaves(value))
      })
      return { queries }
    },
    onError: (_error, _variables, context) => {
      context?.queries.forEach(([key, value]) => queryClient.setQueryData(key, value))
    },
    onSettled: () => {
      window.setTimeout(
        () => {
          queryClient.invalidateQueries({ queryKey: ['leaves', branchId] })
          queryClient.invalidateQueries({ queryKey: ['user'] })
        },
        500,
      )
    },
  })

  const isOwner = sameUsername(auth.user?.username, leaf.authorName)
  const canLike = auth.isAuthenticated && auth.user?.emailVerified && !isOwner
  const likeTitle = !auth.isAuthenticated
    ? 'Sign in to mark Leaves as helpful'
    : isOwner
      ? 'You cannot mark your own Leaf as helpful'
      : !auth.user?.emailVerified
        ? 'Verify your email to mark Leaves as helpful'
        : leaf.likedByCurrentUser
          ? 'Remove helpful mark'
          : 'Mark as helpful'
  const helpfulMarksLabel = `${leaf.rating} ${leaf.rating === 1 ? 'helpful mark' : 'helpful marks'}`

  return (
    <article className="leaf" id={`leaf-${leaf.id}`}>
      <div className="leaf__line" aria-hidden="true" />
      <Avatar username={leaf.authorName} size="small" />
      <div className="leaf__body">
        <div className="leaf__meta">
          <Link to={`/u/${encodeURIComponent(leaf.authorName)}`}>
            {leaf.authorName}
          </Link>
          <span aria-hidden="true">·</span>
          <time dateTime={leaf.createdAt}>{formatRelativeDate(leaf.createdAt)}</time>
          {leaf.updatedAt && leaf.updatedAt !== leaf.createdAt && <span>edited</span>}
        </div>

        {!editing ? (
          <p className="leaf__text">{leaf.commentary}</p>
        ) : (
          <form
            className="leaf-editor"
            onSubmit={(event) => {
              event.preventDefault()
              updateMutation.mutate()
            }}
          >
            <Field
              id={`leaf-${leaf.id}-commentary`}
              as="textarea"
              rows={4}
              label="Comment text"
              value={commentary}
              onChange={(event) => setCommentary(event.target.value)}
              error={updateMutation.error?.fieldErrors?.commentary}
              maxLength={10_000}
              required
            />
            <div className="form-actions">
              <button
                className="button button--quiet"
                type="button"
                onClick={() => {
                  setCommentary(leaf.commentary)
                  setEditing(false)
                }}
              >
                Cancel
              </button>
              <button className="button button--primary" disabled={updateMutation.isPending}>
                {updateMutation.isPending ? 'Saving…' : 'Save'}
              </button>
            </div>
          </form>
        )}

        {(updateMutation.isError || deleteMutation.isError || likeMutation.isError) && (
          <p className="inline-error" role="alert">
            {(updateMutation.error || deleteMutation.error || likeMutation.error)?.message}
          </p>
        )}

        {!editing && (
          <div className="leaf__actions">
            <button
              type="button"
              className={leaf.likedByCurrentUser ? 'is-liked' : ''}
              aria-label={`${likeTitle}. ${helpfulMarksLabel}`}
              aria-pressed={leaf.likedByCurrentUser}
              disabled={!canLike || likeMutation.isPending}
              title={likeTitle}
              onClick={() => likeMutation.mutate()}
            >
              <Heart size={15} aria-hidden="true" />
              {leaf.rating}
            </button>
            {isOwner && (
              <button type="button" onClick={() => setEditing(true)}>
                <Edit3 size={15} aria-hidden="true" />
                Edit
              </button>
            )}
            {isOwner && (
              <button
                className="danger-link"
                type="button"
                onClick={() => setConfirmDelete(true)}
              >
                <Trash2 size={15} aria-hidden="true" />
                Delete
              </button>
            )}
          </div>
        )}
      </div>

      <ConfirmDialog
        open={confirmDelete}
        title="Delete Leaf?"
        description="This comment and its ratings will be permanently deleted."
        busy={deleteMutation.isPending}
        onCancel={() => setConfirmDelete(false)}
        onConfirm={() => deleteMutation.mutate()}
      />
    </article>
  )
}
