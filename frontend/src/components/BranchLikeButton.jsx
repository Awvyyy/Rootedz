import { useMutation, useQueryClient } from '@tanstack/react-query'
import { Heart } from 'lucide-react'
import { branchesApi } from '../api/branches'
import { useAuth } from '../auth/context'
import { sameUsername } from '../utils/identity'

function toggleBranchLike(branch, branchId) {
  if (!branch || String(branch.id) !== String(branchId)) return branch

  const wasLiked = Boolean(branch.likedByCurrentUser)
  return {
    ...branch,
    likedByCurrentUser: !wasLiked,
    rating: Math.max(0, (branch.rating ?? 0) + (wasLiked ? -1 : 1)),
  }
}

function toggleBranchInList(data, branchId) {
  if (data?.pages) {
    return {
      ...data,
      pages: data.pages.map((page) => toggleBranchInList(page, branchId)),
    }
  }
  if (!data?.branches) return data
  return {
    ...data,
    branches: data.branches.map((branch) => toggleBranchLike(branch, branchId)),
  }
}

export function BranchLikeButton({ branch }) {
  const auth = useAuth()
  const queryClient = useQueryClient()
  const isLiked = Boolean(branch.likedByCurrentUser)
  const rating = branch.rating ?? 0
  const isOwner = sameUsername(auth.user?.username, branch.authorName)
  const canLike = auth.isAuthenticated && auth.user?.emailVerified && !isOwner

  const likeMutation = useMutation({
    mutationFn: () =>
      isLiked
        ? branchesApi.unlike(branch.id, auth.token)
        : branchesApi.like(branch.id, auth.token),
    onMutate: async () => {
      await Promise.all([
        queryClient.cancelQueries({ queryKey: ['branch'] }),
        queryClient.cancelQueries({ queryKey: ['branches'] }),
      ])

      const detailQueries = queryClient.getQueriesData({ queryKey: ['branch'] })
      const listQueries = queryClient.getQueriesData({ queryKey: ['branches'] })

      detailQueries.forEach(([key, value]) => {
        queryClient.setQueryData(key, toggleBranchLike(value, branch.id))
      })
      listQueries.forEach(([key, value]) => {
        queryClient.setQueryData(key, toggleBranchInList(value, branch.id))
      })

      return { detailQueries, listQueries }
    },
    onError: (_error, _variables, context) => {
      context?.detailQueries.forEach(([key, value]) => {
        queryClient.setQueryData(key, value)
      })
      context?.listQueries.forEach(([key, value]) => {
        queryClient.setQueryData(key, value)
      })
    },
    onSettled: () => {
      window.setTimeout(() => {
        queryClient.invalidateQueries({ queryKey: ['branch'] })
        queryClient.invalidateQueries({ queryKey: ['branches'] })
        queryClient.invalidateQueries({ queryKey: ['user'] })
      }, 500)
    },
  })

  const title = !auth.isAuthenticated
    ? 'Sign in to like Branches'
    : isOwner
      ? 'You cannot like your own Branch'
      : !auth.user?.emailVerified
      ? 'Verify your email to like Branches'
      : isLiked
        ? 'Remove like'
        : 'Like this Branch'
  const countLabel = `${rating} ${rating === 1 ? 'like' : 'likes'}`

  return (
    <>
      <button
        className={`branch-like-button${isLiked ? ' is-liked' : ''}`}
        type="button"
        aria-label={`${title}: ${branch.title}. ${countLabel}`}
        aria-pressed={isLiked}
        title={title}
        disabled={!canLike || likeMutation.isPending}
        onClick={() => likeMutation.mutate()}
      >
        <Heart size={16} aria-hidden="true" />
        {rating}
      </button>
      {likeMutation.isError && (
        <span className="branch-like-error" role="alert">
          Could not update like. Try again.
        </span>
      )}
    </>
  )
}
