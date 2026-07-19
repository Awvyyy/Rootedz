export function mergePageItems(pages, field) {
  const itemsById = new Map()

  pages?.forEach((page) => {
    page?.[field]?.forEach((item) => {
      itemsById.set(String(item.id), item)
    })
  })

  return [...itemsById.values()]
}
