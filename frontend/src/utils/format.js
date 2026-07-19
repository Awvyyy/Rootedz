const relativeFormatter = new Intl.RelativeTimeFormat('en', { numeric: 'auto' })

export function formatRelativeDate(value) {
  if (!value) return 'just now'

  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return 'recently'

  const seconds = Math.round((date.getTime() - Date.now()) / 1000)
  const ranges = [
    ['year', 31_536_000],
    ['month', 2_592_000],
    ['week', 604_800],
    ['day', 86_400],
    ['hour', 3_600],
    ['minute', 60],
  ]

  for (const [unit, secondsInUnit] of ranges) {
    if (Math.abs(seconds) >= secondsInUnit) {
      return relativeFormatter.format(Math.round(seconds / secondsInUnit), unit)
    }
  }

  return 'just now'
}

export function splitTags(tags) {
  if (!tags) return []
  return tags
    .split(/[,#]/)
    .map((tag) => tag.trim())
    .filter(Boolean)
    .slice(0, 6)
}

export function initials(name = 'R') {
  return name.trim().slice(0, 2).toUpperCase() || 'R'
}
