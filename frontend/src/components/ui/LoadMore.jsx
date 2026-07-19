export function LoadMore({
  hasNext,
  isLoading,
  onLoadMore,
  itemName,
  error = false,
  className = '',
}) {
  const containerClass = `load-more${className ? ` ${className}` : ''}`

  return (
    <div className={containerClass} aria-live="polite">
      {hasNext ? (
        <button
          className="button button--quiet"
          type="button"
          disabled={isLoading}
          aria-busy={isLoading}
          onClick={onLoadMore}
        >
          {isLoading ? `Loading more ${itemName}...` : `Load more ${itemName}`}
        </button>
      ) : (
        <p role="status">All {itemName} loaded.</p>
      )}
      {error && (
        <p className="load-more__error" role="alert">
          Could not load more {itemName}. Try again.
        </p>
      )}
    </div>
  )
}
