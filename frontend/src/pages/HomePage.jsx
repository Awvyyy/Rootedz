import { useDeferredValue, useMemo, useState } from 'react'
import { useInfiniteQuery } from '@tanstack/react-query'
import { ArrowUpDown, Search } from 'lucide-react'
import { Link } from 'react-router-dom'
import { branchesApi } from '../api/branches'
import { rootsApi } from '../api/roots'
import { useAuth } from '../auth/context'
import { BranchCard } from '../components/BranchCard'
import { LoadMore } from '../components/ui/LoadMore'
import { EmptyState, ErrorState, PageLoader } from '../components/ui/States'
import { mergePageItems } from '../utils/pagination'

const FEED_PAGE_SIZE = 25
const ROOT_PAGE_SIZE = 8

export function HomePage() {
  const auth = useAuth()
  const viewerKey =
    auth.user?.id ?? auth.user?.username ?? (auth.token ? 'authenticated' : 'guest')
  const [search, setSearch] = useState('')
  const [sort, setSort] = useState('new')
  const deferredSearch = useDeferredValue(search.trim().toLowerCase())

  const branchesQuery = useInfiniteQuery({
    queryKey: ['branches', 'all', viewerKey],
    queryFn: ({ pageParam, signal }) =>
      branchesApi.list(null, auth.token, pageParam, FEED_PAGE_SIZE, signal),
    initialPageParam: 0,
    getNextPageParam: (lastPage) =>
      lastPage.hasNext ? lastPage.page + 1 : undefined,
  })
  const rootsQuery = useInfiniteQuery({
    queryKey: ['roots', 'home'],
    queryFn: ({ pageParam, signal }) =>
      rootsApi.list(pageParam, ROOT_PAGE_SIZE, signal),
    initialPageParam: 0,
    getNextPageParam: (lastPage) =>
      lastPage.hasNext ? lastPage.page + 1 : undefined,
  })

  const loadedBranches = useMemo(
    () => mergePageItems(branchesQuery.data?.pages, 'branches'),
    [branchesQuery.data],
  )
  const roots = useMemo(
    () => mergePageItems(rootsQuery.data?.pages, 'roots'),
    [rootsQuery.data],
  )

  const branches = useMemo(() => {
    const filtered = deferredSearch
      ? loadedBranches.filter((branch) =>
          [
            branch.title,
            branch.description,
            branch.rootTitle,
            branch.authorName,
            branch.tags,
          ]
            .filter(Boolean)
            .some((value) => value.toLowerCase().includes(deferredSearch)),
        )
      : loadedBranches

    return [...filtered].sort((left, right) => {
      if (sort === 'active') {
        return (
          right.commentsCount + right.rating -
          (left.commentsCount + left.rating)
        )
      }
      return new Date(right.createdAt || 0) - new Date(left.createdAt || 0)
    })
  }, [deferredSearch, loadedBranches, sort])

  return (
    <div className="feed-page">
      <header className="page-header page-header--feed">
        <div>
          <p className="eyebrow">Global feed</p>
          <h1>What people are discussing now</h1>
          <p>Branches from all public Rootedz communities.</p>
        </div>
        {auth.isAuthenticated && (
          <Link className="button button--primary" to="/roots/new">
            Create Root
          </Link>
        )}
      </header>

      {roots.length > 0 && (
        <section className="root-strip" aria-labelledby="root-strip-title">
          <div className="root-strip__heading">
            <h2 id="root-strip-title">Communities</h2>
            <span>{rootsQuery.data?.pages[0]?.totalElements ?? roots.length}</span>
          </div>
          <div className="root-strip__items">
            {roots.map((root) => (
              <Link key={root.id ?? root.title} to={`/r/${encodeURIComponent(root.title)}`}>
                <strong>{root.title}</strong>
                <span>{root.description}</span>
              </Link>
            ))}
          </div>
          <LoadMore
            hasNext={rootsQuery.hasNextPage}
            isLoading={rootsQuery.isFetchingNextPage}
            onLoadMore={() => rootsQuery.fetchNextPage()}
            itemName="communities"
            error={rootsQuery.isFetchNextPageError}
            className="load-more--compact"
          />
        </section>
      )}

      <div className="feed-toolbar">
        <label className="search-field">
          <Search size={17} aria-hidden="true" />
          <span className="sr-only">Search posts</span>
          <input
            type="search"
            placeholder="Title, author, Root, or tag"
            value={search}
            onChange={(event) => setSearch(event.target.value)}
          />
        </label>
        <label className="sort-control">
          <ArrowUpDown size={16} aria-hidden="true" />
          <span className="sr-only">Sort</span>
          <select value={sort} onChange={(event) => setSort(event.target.value)}>
            <option value="new">Newest first</option>
            <option value="active">Most active first</option>
          </select>
        </label>
      </div>

      {branchesQuery.isPending && <PageLoader label="Loading feed" />}
      {branchesQuery.isError && loadedBranches.length === 0 && (
        <ErrorState
          error={branchesQuery.error}
          onRetry={() => branchesQuery.refetch()}
        />
      )}

      {branches.length > 0 && (
        <div className="branch-feed" aria-live="polite">
          {branches.map((branch) => (
            <BranchCard key={branch.id} branch={branch} />
          ))}
        </div>
      )}

      {loadedBranches.length > 0 && (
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
          title={
            search ? 'No match in the loaded posts' : 'The feed has not taken root yet'
          }
          description={
            search
              ? branchesQuery.hasNextPage
                ? 'Load more posts to search further, or change your query.'
                : 'Try changing your query or clearing the search.'
              : 'Create the first Root, then publish a Branch in it.'
          }
          action={
            search ? (
              <button className="button button--quiet" onClick={() => setSearch('')}>
                Clear search
              </button>
            ) : auth.isAuthenticated ? (
              <Link className="button button--primary" to="/roots/new">
                Create the first Root
              </Link>
            ) : (
              <Link className="button button--primary" to="/register">
                Join Rootedz
              </Link>
            )
          }
        />
      )}
    </div>
  )
}
