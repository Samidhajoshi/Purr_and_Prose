import { useRef } from 'react'
import { Link } from 'react-router-dom'
import { ChevronLeft, ChevronRight, RefreshCw } from 'lucide-react'
import BookCover from '../books/BookCover'
import LevelBadge from '../books/LevelBadge'
import { RatingDisplay } from '../books/StarRating'

/** A small, upright card for horizontally scrolling rows. One link = one tab stop. */
function ShelfBook({ book, note }) {
  return (
    <Link
      to={`/books/${book.id}`}
      className="group flex h-full w-36 flex-col gap-2 rounded-2xl p-2 transition hover:-translate-y-1 hover:bg-white/70 focus-visible:-translate-y-1 sm:w-40"
    >
      <BookCover book={book} size="sm" className="w-full transition duration-300 group-hover:-rotate-2" />
      <span className="font-display font-bold leading-snug text-primary line-clamp-2 group-hover:underline group-hover:decoration-accent group-hover:decoration-2 group-hover:underline-offset-4">
        {book.title}
      </span>
      <span className="text-sm font-semibold text-secondary line-clamp-1">{book.authors.map((a) => a.name).join(', ')}</span>
      <span className="flex flex-wrap items-center gap-1.5">
        <RatingDisplay value={book.averageRating} count={book.ratingsCount} />
      </span>
      <LevelBadge level={book.readingLevel} />
      {note && <span className="text-xs italic text-secondary line-clamp-2">{note}</span>}
    </Link>
  )
}

function RowSkeleton() {
  return (
    <div className="flex gap-4 overflow-hidden" role="status" aria-label="Loading books">
      {[0, 1, 2, 3, 4].map((i) => (
        <div key={i} className="flex w-36 shrink-0 animate-pulse flex-col gap-2 p-2 sm:w-40" aria-hidden="true">
          <div className="aspect-[2/3] w-full rounded-lg bg-petal" />
          <div className="h-4 w-3/4 rounded bg-blush" />
          <div className="h-3 w-1/2 rounded bg-wash" />
        </div>
      ))}
    </div>
  )
}

/**
 * A titled, horizontally scrolling row of books.
 * `items` are { book, note? }. `label` is a plain-text name when `title` is JSX. `empty` is shown when loaded with no items; `error` when the load failed.
 */
export default function BookShelfRow({ id, title, label, subtitle, badge, loading, error, onRetry, items, empty }) {
  const scroller = useRef(null)
  const scroll = (dir) => {
    const el = scroller.current
    if (el) el.scrollBy({ left: dir * el.clientWidth * 0.8, behavior: 'smooth' })
  }
  const hasItems = items && items.length > 0
  const name = label ?? (typeof title === 'string' ? title : 'this shelf')

  return (
    <section aria-labelledby={id} className="flex flex-col gap-3">
      <div className="flex flex-wrap items-end justify-between gap-3">
        <div className="min-w-0">
          <h2 id={id} className="flex flex-wrap items-center gap-2 text-2xl font-bold">
            {title}
            {badge && <span className="rounded-full bg-petal px-2.5 py-0.5 font-sans text-xs font-bold text-primary">{badge}</span>}
          </h2>
          {subtitle && <p className="text-secondary">{subtitle}</p>}
        </div>
        {hasItems && items.length > 3 && (
          <div className="hidden gap-2 sm:flex">
            <button type="button" onClick={() => scroll(-1)} aria-label={`Scroll ${name} left`}
              className="rounded-full border border-accent bg-white/70 p-2 text-primary transition hover:bg-petal">
              <ChevronLeft className="size-5" aria-hidden="true" />
            </button>
            <button type="button" onClick={() => scroll(1)} aria-label={`Scroll ${name} right`}
              className="rounded-full border border-accent bg-white/70 p-2 text-primary transition hover:bg-petal">
              <ChevronRight className="size-5" aria-hidden="true" />
            </button>
          </div>
        )}
      </div>

      {loading && !items && <RowSkeleton />}

      {error && (
        <p className="flex flex-wrap items-center gap-3 rounded-2xl bg-wash px-4 py-3 text-secondary">
          {error.status === 503 ? 'Our recommendation cat is napping, so this shelf is empty for now.' : 'This shelf could not be loaded.'}
          {onRetry && (
            <button type="button" onClick={onRetry} className="inline-flex items-center gap-1 font-bold text-primary underline">
              <RefreshCw className="size-4" aria-hidden="true" /> Try again
            </button>
          )}
        </p>
      )}

      {!error && items && !hasItems && empty}

      {hasItems && (
        <ul ref={scroller} className="-mx-2 flex snap-x snap-mandatory gap-2 overflow-x-auto pb-2 [scrollbar-width:thin]">
          {items.map(({ book, note }) => (
            <li key={book.id} className="shrink-0 snap-start">
              <ShelfBook book={book} note={note} />
            </li>
          ))}
        </ul>
      )}
    </section>
  )
}
