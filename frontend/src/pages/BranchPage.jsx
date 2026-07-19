import { useMemo, useState } from 'react'
import {
  useInfiniteQuery,
  useMutation,
  useQuery,
  useQueryClient,
} from '@tanstack/react-query'
import { Edit3, MessageSquare, Trash2 } from 'lucide-react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { branchesApi } from '../api/branches'
import { leavesApi } from '../api/leaves'
import { useAuth } from '../auth/context'
import { BranchLikeButton } from '../components/BranchLikeButton'
import { LeafItem } from '../components/LeafItem'
import { Avatar } from '../components/ui/Avatar'
import { ConfirmDialog } from '../components/ui/ConfirmDialog'
import { Field } from '../components/ui/Field'
import { LoadMore } from '../components/ui/LoadMore'
import { EmptyState, ErrorState, PageLoader } from '../components/ui/States'
import { formatRelativeDate, splitTags } from '../utils/format'
import { sameUsername } from '../utils/identity'
import { mergePageItems } from '../utils/pagination'

const LEAF_PAGE_SIZE = 25

export function BranchPage() {
  const { branchId } = useParams()
  const auth = useAuth()
  const viewerKey =
    auth.user?.id ?? auth.user?.username ?? (auth.token ? 'authenticated' : 'guest')
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const [editing, setEditing] = useState(false)
  const [description, setDescription] = useState(null)
  const [commentary, setCommentary] = useState('')
  const [confirmDelete, setConfirmDelete] = useState(false)

  const branchQuery = useQuery({
    queryKey: ['branch', branchId, viewerKey],
    queryFn: ({ signal }) => branchesApi.get(branchId, auth.token, signal),
  })
  const leavesQuery = useInfiniteQuery({
    queryKey: ['leaves', branchId, viewerKey],
    queryFn: ({ pageParam, signal }) =>
      leavesApi.list(branchId, auth.token, pageParam, LEAF_PAGE_SIZE, signal),
    initialPageParam: 0,
    getNextPageParam: (lastPage) =>
      lastPage.hasNext ? lastPage.page + 1 : undefined,
  })
  const leaves = useMemo(
    () => mergePageItems(leavesQuery.data?.pages, 'leaves'),
    [leavesQuery.data],
  )

  const updateMutation = useMutation({
    mutationFn: () =>
      branchesApi.update(
        branchQuery.data.title,
        {
          newDescription: (description ?? branchQuery.data.description).trim(),
        },
        auth.token,
      ),
    onSuccess: (branch) => {
      queryClient.setQueryData(['branch', branchId, viewerKey], branch)
      queryClient.invalidateQueries({ queryKey: ['branches'] })
      setEditing(false)
    },
  })

  const deleteMutation = useMutation({
    mutationFn: () => branchesApi.remove(branchQuery.data.title, auth.token),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['branches'] })
      queryClient.invalidateQueries({ queryKey: ['user'] })
      queryClient.invalidateQueries({ queryKey: ['current-user'] })
      navigate(`/r/${encodeURIComponent(branchQuery.data.rootTitle)}`)
    },
  })

  const createLeafMutation = useMutation({
    mutationFn: () =>
      leavesApi.create(
        { branchId: Number(branchId), commentary: commentary.trim() },
        auth.token,
      ),
    onSuccess: () => {
      setCommentary('')
      queryClient.invalidateQueries({ queryKey: ['leaves', branchId] })
      queryClient.invalidateQueries({ queryKey: ['branch', branchId] })
      queryClient.invalidateQueries({ queryKey: ['branches'] })
      queryClient.invalidateQueries({ queryKey: ['user'] })
      queryClient.invalidateQueries({ queryKey: ['current-user'] })
    },
  })

  if (branchQuery.isPending) return <PageLoader label="Opening post" />
  if (branchQuery.isError) {
    return (
      <ErrorState error={branchQuery.error} onRetry={() => branchQuery.refetch()} />
    )
  }

  const branch = branchQuery.data
  const tags = splitTags(branch.tags)
  const isOwner = sameUsername(auth.user?.username, branch.authorName)

  return (
    <div className="discussion-page">
      <nav className="breadcrumbs" aria-label="Breadcrumbs">
        <Link to="/">Feed</Link>
        <span aria-hidden="true">/</span>
        <Link to={`/r/${encodeURIComponent(branch.rootTitle)}`}>
          r/{branch.rootTitle}
        </Link>
        <span aria-hidden="true">/</span>
        <span>Branch</span>
      </nav>

      <article className="branch-detail">
        <header>
          <div className="branch-detail__meta">
            <Avatar username={branch.authorName} size="small" />
            <Link to={`/u/${encodeURIComponent(branch.authorName)}`}>
              {branch.authorName}
            </Link>
            <span aria-hidden="true">·</span>
            <time dateTime={branch.createdAt}>
              {formatRelativeDate(branch.createdAt)}
            </time>
          </div>
          <h1>{branch.title}</h1>
        </header>

        {!editing ? (
          <p className="branch-detail__text">{branch.description}</p>
        ) : (
          <form
            className="inline-editor"
            onSubmit={(event) => {
              event.preventDefault()
              updateMutation.mutate()
            }}
          >
            <Field
              id="edit-branch-description"
              as="textarea"
              rows={8}
              label="Post body"
              value={description ?? branch.description}
              onChange={(event) => setDescription(event.target.value)}
              error={updateMutation.error?.fieldErrors?.newDescription}
              maxLength={10_000}
              required
            />
            {updateMutation.isError && (
              <p className="form-alert" role="alert">
                {updateMutation.error.message}
              </p>
            )}
            <div className="form-actions">
              <button
                className="button button--quiet"
                type="button"
                onClick={() => {
                  setDescription(branch.description)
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

        {branch.containsPhoto && branch.photoUrl && (
          <figure className="branch-detail__media">
            <img src={branch.photoUrl} alt={`Image for post “${branch.title}”`} />
          </figure>
        )}

        {tags.length > 0 && (
          <ul className="tag-list" aria-label="Tags">
            {tags.map((tag) => (
              <li key={tag}>#{tag}</li>
            ))}
          </ul>
        )}

        <footer className="branch-detail__footer">
          <span>
            <MessageSquare size={16} aria-hidden="true" />
            {branch.commentsCount} replies
          </span>
          <BranchLikeButton branch={branch} />
          {isOwner && !editing && (
            <button
              type="button"
              onClick={() => {
                setDescription(branch.description)
                setEditing(true)
              }}
            >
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
        </footer>
      </article>

      <section className="leaf-section" id="leaves" aria-labelledby="leaves-heading">
        <div className="section-heading">
          <div>
            <p className="eyebrow">Discussion</p>
            <h2 id="leaves-heading">Leaves</h2>
          </div>
          <span>
            {leavesQuery.data?.pages[0]?.totalElements ??
              (leavesQuery.isPending ? '-' : leaves.length)}
          </span>
        </div>

        {auth.isAuthenticated ? (
          <form
            className="leaf-composer"
            onSubmit={(event) => {
              event.preventDefault()
              createLeafMutation.mutate()
            }}
          >
            <Avatar
              username={auth.user?.username}
              src={auth.user?.profilePictureUrl}
              size="small"
            />
            <div>
              <Field
                id="new-leaf"
                as="textarea"
                rows={4}
                label="Add a Leaf"
                placeholder="Continue the discussion…"
                value={commentary}
                onChange={(event) => setCommentary(event.target.value)}
                error={createLeafMutation.error?.fieldErrors?.commentary}
                disabled={!auth.user?.emailVerified}
                maxLength={10_000}
                required
              />
              {!auth.user?.emailVerified && (
                <p className="form-note">Verify your email before commenting.</p>
              )}
              {createLeafMutation.isError && (
                <p className="form-alert" role="alert">
                  {createLeafMutation.error.message}
                </p>
              )}
              <div className="composer-actions">
                <span>{commentary.length}/10000</span>
                <button
                  className="button button--primary"
                  disabled={createLeafMutation.isPending || !auth.user?.emailVerified}
                >
                  {createLeafMutation.isPending ? 'Posting…' : 'Post'}
                </button>
              </div>
            </div>
          </form>
        ) : (
          <div className="login-prompt">
            <p>Sign in to join the discussion.</p>
            <Link className="button button--primary" to="/login">
              Sign in
            </Link>
          </div>
        )}

        {leavesQuery.isPending && <PageLoader label="Loading replies" />}
        {leavesQuery.isError && leaves.length === 0 && (
          <ErrorState error={leavesQuery.error} onRetry={() => leavesQuery.refetch()} />
        )}
        {leaves.length > 0 && (
          <div className="leaf-thread">
            {leaves.map((leaf) => (
              <LeafItem key={leaf.id} leaf={leaf} branchId={branchId} />
            ))}
          </div>
        )}
        {leaves.length > 0 && (
          <LoadMore
            hasNext={leavesQuery.hasNextPage}
            isLoading={leavesQuery.isFetchingNextPage}
            onLoadMore={() => leavesQuery.fetchNextPage()}
            itemName="replies"
            error={leavesQuery.isFetchNextPageError}
          />
        )}
        {leavesQuery.isSuccess && leaves.length === 0 && (
          <EmptyState
            title="No replies yet"
            description="The first Leaf often sets the tone for the whole discussion."
          />
        )}
      </section>

      {deleteMutation.isError && (
        <p className="form-alert" role="alert">
          {deleteMutation.error.message}
        </p>
      )}
      <ConfirmDialog
        open={confirmDelete}
        title={`Delete Branch “${branch.title}”?`}
        description="This cannot be undone. Branches with existing Leaves may not be deleted."
        busy={deleteMutation.isPending}
        onCancel={() => setConfirmDelete(false)}
        onConfirm={() => deleteMutation.mutate()}
      />
    </div>
  )
}
