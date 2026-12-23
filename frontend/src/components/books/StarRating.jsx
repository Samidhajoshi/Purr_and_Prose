import { Star } from 'lucide-react'

/** Read-only average rating, e.g. "★ 4.2 (1,123)". */
export function RatingDisplay({ value, count, className = '' }) {
  if (value == null) return <span className={`text-xs text-secondary ${className}`}>Not rated yet</span>
  return (
    <span className={`inline-flex items-center gap-1 text-sm font-bold text-primary ${className}`}>
      <Star className="size-4 fill-[#F2C14E] text-[#D9A23A]" aria-hidden="true" />
      {Number(value).toFixed(1)}
      {count > 0 && <span className="font-semibold text-secondary">({count.toLocaleString()})</span>}
      <span className="sr-only"> out of 5</span>
    </span>
  )
}

/** Accessible 1–5 star input (a radio group). Click the current value again to clear it. */
export function StarInput({ value, onChange, label = 'Your rating', size = 'size-7' }) {
  return (
    <fieldset className="flex flex-col gap-1">
      <legend className="mb-1 text-sm font-bold text-primary">{label}</legend>
      <div className="flex gap-1" role="radiogroup">
        {[1, 2, 3, 4, 5].map((n) => {
          const active = value != null && n <= value
          return (
            <button
              key={n}
              type="button"
              role="radio"
              aria-checked={value === n}
              aria-label={`${n} star${n > 1 ? 's' : ''}`}
              onClick={() => onChange(value === n ? null : n)}
              className="rounded-md p-0.5 transition hover:scale-110"
            >
              <Star className={`${size} ${active ? 'fill-[#F2C14E] text-[#D9A23A]' : 'text-secondary/35'}`} />
            </button>
          )
        })}
      </div>
    </fieldset>
  )
}
