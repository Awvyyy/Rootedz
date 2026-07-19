import { useMemo, useState } from 'react'
import {
  useInfiniteQuery,
  useMutation,
  useQuery,
  useQueryClient,
} from '@tanstack/react-query'
import { CalendarDays, Edit3, Plus, Trash2 } from 'lucide-react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { branchesApi } from '../api/branches'
import { rootsApi } from '../api/roots'
import { useAuth } from '../auth/context'
import { BranchCard } from '../components/BranchCard'
import { ConfirmDialog } from '../components/ui/ConfirmDialog'
import { Field } from '../components/ui/Field'
import { LoadMore } from '../components/ui/LoadMore'
import { EmptyState, ErrorState, PageLoader } from '../components/ui/States'
import { sameUsername } from '../utils/identity'
import { mergePageItems } from '../utils/pagination'

const BRANCH_PAGE_SIZE = 25

export function RootPage() {
  const { rootTitle } = useParams()
  const auth = useAuth()
  const viewerKey =
    auth.user?.id ?? auth.user?.username ?? (auth.token ? 'authenticated' : 'guest')
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const [editing, setEditing] = useState(false)
  const [description, setDescription] = useState(null)
  const [confirmDelete, setConfirmDelete] = useState(false)

  const rootQuery = useQuery({
    queryKey: ['root', rootTitle],
    queryFn: ({ signal }) => rootsApi.get(rootTitle, signal),
  })
  const branchesQuery = useInfiniteQuery({
    queryKey: ['branches', rootTitle, viewerKey],
    queryFn: ({ pageParam, signal }) =>
      branchesApi.list(
        rootTitle,
        auth.token,
        pageParam,
        BRANCH_PAGE_SIZE,
        signal,
      ),
    initialPageParam: 0,
    getNextPageParam: (lastPage) =>
      lastPage.hasNext ? lastPage.page + 1 : undefined,
  })
  const branches = useMemo(
    () => mergePageItems(branchesQuery.data?.pages, 'branches'),
    [branchesQuery.data],
  )

  const updateMutation = useMutation({
    mutationFn: () =>
      rootsApi.update(
        rootTitle,
        { newDescription: (description ?? rootQuery.data.description).trim() },
        auth.token,
      ),
    onSuccess: (updatedRoot) => {
      queryClient.setQueryData(['root', rootTitle], updatedRoot)
      queryClient.invalidateQueries({ queryKey: ['roots'] })
      setEditing(false)
    },
  })

  const deleteMutation = useMutation({
    mutationFn: () => rootsApi.remove(rootTitle, auth.token),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['roots'] })
      queryClient.invalidateQueries({ queryKey: ['branches'] })
      queryClient.invalidateQueries({ queryKey: ['user'] })
      queryClient.invalidateQueries({ queryKey: ['current-user'] })
      navigate('/')
    },
  })

  if (rootQuery.isPending) return <PageLoader label="Opening Root" />
  if (rootQuery.isError) {
    return <ErrorState error={rootQuery.error} onRetry={() => rootQuery.refetch()} />
  }

  const root = rootQuery.data
  const isOwner = sameUsername(auth.user?.username, root.authorUsername)

  return (
    <div className="root-page">
      <header className="root-hero">
        <div className="root-hero__glyph" aria-hidden="true">
          {root.title.slice(0, 1).toUpperCase()}
        </div>
        <div className="root-hero__content">
          <p className="eyebrow">Root · community</p>
          <h1>{root.title}</h1>
          {!editing ? (
            <p className="root-hero__description">{root.description}</p>
          ) : (
            <form
              className="inline-editor"
              onSubmit={(event) => {
                event.preventDefault()
                updateMutation.mutate()
              }}
            >
              <Field
                id="edit-root-description"
                as="textarea"
                rows={5}
                label="Root description"
                value={description ?? root.description}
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
                    setDescription(root.description)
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

          <div className="root-hero__meta">
            <span>
              Created by{' '}
              <Link to={`/u/${encodeURIComponent(root.authorUsername)}`}>
                {root.authorUsername}
              </Link>
            </span>
            {root.createdAt && (
              <span>
                <CalendarDays size={15} aria-hidden="true" />
                {new Intl.DateTimeFormat('en', { dateStyle: 'medium' }).format(
                  new Date(root.createdAt),
                )}
              </span>
            )}
          </div>
        </div>

        <div className="root-hero__actions">
          {auth.isAuthenticated && (
            <Link
              className="button button--primary"
              to={`/r/${encodeURIComponent(root.title)}/new`}
            >
              <Plus size={17} aria-hidden="true" />
              New Branch
            </Link>
          )}
          {isOwner && !editing && (
            <button
              className="button button--quiet"
              onClick={() => {
                setDescription(root.description)
                setEditing(true)
              }}
            >
              <Edit3 size={16} aria-hidden="true" />
              Edit
            </button>
          )}
          {isOwner && (
            <button
              className="icon-button icon-button--danger"
              type="button"
              aria-label="Delete Root"
              onClick={() => setConfirmDelete(true)}
            >
              <Trash2 size={17} aria-hidden="true" />
            </button>
          )}
        </div>
      </header>

      <div className="section-heading">
        <div>
          <p className="eyebrow">Posts</p>
          <h2>Branches in r/{root.title}</h2>
        </div>
        <span>
          {branchesQuery.data?.pages[0]?.totalElements ??
            (branchesQuery.isPending ? '-' : branches.length)}
        </span>
      </div>

      {branchesQuery.isPending && <PageLoader label="Loading posts" />}
      {branchesQuery.isError && branches.length === 0 && (
        <ErrorState
          error={branchesQuery.error}
          onRetry={() => branchesQuery.refetch()}
        />
      )}
      {branches.length > 0 && (
        <div className="branch-feed">
          {branches.map((branch) => (
            <BranchCard key={branch.id} branch={branch} />
          ))}
        </div>
      )}
      {branches.length > 0 && (
        <LoadMore
          hasNext={branchesQuery.hasNextPage}
          isLoading={branchesQuery.isFetchingNextPage}
          onLoadMore={() => branchesQuery.fetchNextPage()}
          itemName="posts"
          error={branchesQuery.isFetchNextPageError}
        />
      )}
      {branchesQuery.isSuccess && branches.length === 0 && (
        <EmptyState
          title="There are no Branches in this Root yet"
          description="Start the first discussion and set the direction for the community."
          action={
            auth.isAuthenticated ? (
              <Link
                className="button button--primary"
                to={`/r/${encodeURIComponent(root.title)}/new`}
              >
                Create Branch
              </Link>
            ) : (
              <Link className="button button--primary" to="/login">
                Sign in to publish
              </Link>
            )
          }
        />
      )}

      {deleteMutation.isError && (
        <p className="form-alert" role="alert">
          {deleteMutation.error.message}
        </p>
      )}

      <ConfirmDialog
        open={confirmDelete}
        title={`Delete Root “${root.title}”?`}
        description="This cannot be undone. Roots with existing Branches may not be deleted."
        busy={deleteMutation.isPending}
        onCancel={() => setConfirmDelete(false)}
        onConfirm={() => deleteMutation.mutate()}
      />
    </div>
  )
}
