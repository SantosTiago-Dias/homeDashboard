import { findIcon } from './serviceIcons'

const FALLBACK_COLORS = ['#7c5cd6', '#2374c6', '#0e7f78', '#b8477f', '#b45318', '#54802a']

function isLight(hex: string) {
  const [r, g, b] = [0, 2, 4].map((i) => parseInt(hex.slice(i, i + 2), 16))
  return 0.299 * r + 0.587 * g + 0.114 * b > 165
}

/** The product's logo if the name is recognised, otherwise its first letter on a colour of its own. */
export function ServiceIcon({ name }: { name: string }) {
  const icon = findIcon(name)
  if (icon) {
    return (
      <span className="icon" aria-hidden="true"
        style={{ background: `#${icon.hex}`, color: isLight(icon.hex) ? '#141b33' : '#fff' }}>
        <svg viewBox="0 0 24 24"><path d={icon.path} fill="currentColor" /></svg>
      </span>
    )
  }
  const sum = [...name].reduce((total, letter) => total + letter.codePointAt(0)!, 0)
  return (
    <span className="icon" aria-hidden="true" style={{ background: FALLBACK_COLORS[sum % FALLBACK_COLORS.length] }}>
      {[...name][0].toUpperCase()}
    </span>
  )
}
