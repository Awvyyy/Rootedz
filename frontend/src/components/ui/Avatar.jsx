import { initials } from '../../utils/format'

export function Avatar({ username, src, size = 'medium' }) {
  return (
      <span className={`avatar avatar--${size}`} aria-hidden="true">
      {src ? <img src={src} alt="" /> : initials(username)}
    </span>
  )
}
