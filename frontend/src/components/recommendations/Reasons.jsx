import { Link } from 'react-router-dom'
import { GraduationCap, Heart, Sparkles, TrendingUp, Users } from 'lucide-react'

/** Each reason names the signal it came from, so the icon tells the reader *what kind* of evidence it is. */
const SIGNAL = {
  content: { icon: Sparkles, label: 'Similar to books you liked' },
  history: { icon: Users, label: 'From your reading history' },
  preference: { icon: Heart, label: 'Matches your preferences' },
  level: { icon: GraduationCap, label: 'Fits your reading level' },
  popularity: { icon: TrendingUp, label: 'Popular with readers' },
}

export const SIGNAL_LABELS = {
  content: 'Similar to books you liked',
  preference: 'Matches your preferences',
  history: 'Fits your reading history',
  level: 'Fits your reading level',
}

/** Compact: the strongest reason only (book cards). */
export function TopReason({ reasons }) {
  const r = reasons?.[0]
  if (!r) return null
  const Icon = (SIGNAL[r.signal] ?? SIGNAL.popularity).icon
  return (
    <p className="mt-auto flex items-start gap-1.5 text-sm font-semibold text-sage-deep">
      <Icon className="mt-0.5 size-4 shrink-0" aria-hidden="true" />
      <span>{r.text}</span>
    </p>
  )
}

/** Full list, with links to the book that triggered a reason (book page). */
export function ReasonList({ reasons }) {
  return (
    <ul className="flex flex-col gap-2">
      {reasons.map((r, i) => {
        const meta = SIGNAL[r.signal] ?? SIGNAL.popularity
        return (
          <li key={i} className="flex items-start gap-2">
            <meta.icon className="mt-0.5 size-4 shrink-0 text-sage-deep" aria-hidden="true" />
            <span>
              {r.text}
              {r.evidenceBookId && (
                <Link to={`/books/${r.evidenceBookId}`} className="ml-1 text-sm font-bold text-plum-soft underline decoration-lavender underline-offset-2 hover:text-plum">
                  see that book
                </Link>
              )}
              <span className="sr-only"> ({meta.label})</span>
            </span>
          </li>
        )
      })}
    </ul>
  )
}
