import { useState } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import { ChevronDown } from 'lucide-react'
import { libraryApi } from '../api/books'
import { useLoader } from '../lib/hooks'
import { STATUSES, STATUS_ORDER } from '../lib/constants'
import BookCover from '../components/books/BookCover'
import { RatingDisplay } from '../components/books/StarRating'
import { ShelfButtons, ShelfDetails } from '../components/library/ShelfEditor'
import CatLoader from '../components/ui/CatLoader'
import EmptyState from '../components/ui/EmptyState'
import Pagination from '../components/ui/Pagination'
import Button from '../components/ui/Button'

const EMPTY = {
  WANT_TO_READ: ['curious', 'Your wishlist is empty', 'Find something tempting in Discover and tap “Want to Read”.'],
  CURRENTLY_READING: ['sleepy', 'Nothing on the nightstand', 'Start a book and it will wait for you here, bookmark and all.'],
  READ: ['thinking', 'No finished books yet', 'Every reader starts somewhere. Your first finished book will sparkle here.'],
  DROPPED: ['happy', 'No dropped books', 'Good news: you have liked everything so far. Or you are very patient.'],
}

function formatDate(d) {
  return d ? new Date(`${d}T00:00:00`).toLocaleDateString(undefined, { day: 'numeric', month: 'short', year: 'numeric' }) : null
}

function EntryRow({ entry, onChanged }) {
  const [open, setOpen] = useState(false)
  const { book } = entry
  const panelId = `entry-${entry.id}`
  return (
    <li className="paper overflow-hidden">
      <div className="flex gap-4 p-4">
        <Link to={`/books/${book.id}`} className="shrink-0">
          <BookCover book={book} size="sm" className="w-16 sm:w-20" />
        </Link>
        <div className="flex min-w-0 flex-1 flex-col gap-1">
          <Link to={`/books/${book.id}`} className="font-display text-lg leading-snug font-bold hover:underline">
            {book.title}
          </Link>
          <p className="text-sm font-semibold text-secondary">{book.authors.map((a) => a.name).join(', ')}</p>
          {entry.status === 'CURRENTLY_READING' && (
            <div className="mt-1 flex items-center gap-2" aria-label={`${entry.progressPercent}% read`}>
              <div className="h-2 flex-1 overflow-hidden rounded-full bg-petal">
                <div className="h-full rounded-full bg-primary transition-all" style={{ width: `${entry.progressPercent}%` }} />
              </div>
              <span className="text-xs font-bold">{entry.progressPercent}%</span>
            </div>
          )}
          {entry.status === 'READ' && entry.rating && <RatingDisplay value={entry.rating} />}
          <p className="text-xs text-secondary">
            {entry.startedAt && <>Started {formatDate(entry.startedAt)}</>}
            {entry.startedAt && entry.finishedAt && ' · '}
            {entry.finishedAt && <>{entry.status === 'DROPPED' ? 'Stopped' : 'Finished'} {formatDate(entry.finishedAt)}</>}
            {!entry.startedAt && !entry.finishedAt && entry.fromOnboarding && 'Read before you joined'}
          </p>
          {entry.notes && <p className="mt-1 text-sm text-secondary italic line-clamp-2">“{entry.notes}”</p>}
        </div>
        <button
          onClick={() => setOpen((o) => !o)}
          aria-expanded={open}
          aria-controls={panelId}
          className="flex h-fit items-center gap-1 rounded-full px-3 py-1.5 text-sm font-bold text-primary hover:bg-petal"
        >
          Edit <ChevronDown className={`size-4 transition ${open ? 'rotate-180' : ''}`} aria-hidden="true" />
        </button>
      </div>
      {open && (
        <div id={panelId} className="flex animate-page-in flex-col gap-4 border-t border-secondary/10 bg-surface/60 p-4">
          <ShelfButtons bookId={book.id} entry={entry} onChange={onChanged} />
          <ShelfDetails key={entry.status} entry={entry} onSaved={onChanged} onRemoved={onChanged} />
        </div>
      )}
    </li>
  )
}

export default function LibraryPage() {
  const [sp, setSp] = useSearchParams()
  const status = STATUS_ORDER.includes(sp.get('shelf')) ? sp.get('shelf') : 'CURRENTLY_READING'
  const page = Number(sp.get('page') ?? 0)
  const { data, error, loading, reload } = useLoader(() => libraryApi.list({ status, page, size: 15 }), [status, page])

  const select = (s) => setSp({ shelf: s })

  return (
    <div className="flex flex-col gap-6">
      <header>
        <h1 className="text-3xl font-bold sm:text-4xl">My Library</h1>
        <p className="text-secondary">Every book you have met, and every one you mean to.</p>
      </header>

      <div role="tablist" aria-label="Shelves" className="flex gap-2 overflow-x-auto pb-1">
        {STATUS_ORDER.map((s) => {
          const meta = STATUSES[s]
          const on = s === status
          return (
            <button
              key={s}
              role="tab"
              aria-selected={on}
              aria-controls="shelf-panel"
              onClick={() => select(s)}
              className={`flex shrink-0 items-center gap-2 rounded-full border-2 px-4 py-2 font-bold transition ${
                on ? 'border-primary bg-primary text-surface' : `border-transparent ${meta.tint} text-primary hover:border-accent`
              }`}
            >
              <meta.icon className="size-4" aria-hidden="true" />
              {meta.label}
              {data?.counts && (
                <span className={`rounded-full px-2 text-xs ${on ? 'bg-surface/20' : 'bg-white/70'}`}>{data.counts[s]}</span>
              )}
            </button>
          )
        })}
      </div>

      <section id="shelf-panel" role="tabpanel" aria-busy={loading}>
        {loading && !data ? (
          <CatLoader message="Dusting off your shelves…" />
        ) : error ? (
          <EmptyState expression="sad" title="Could not open your library" action={<Button onClick={reload}>Try again</Button>}>
            {error.message}
          </EmptyState>
        ) : data.entries.items.length === 0 ? (
          <EmptyState expression={EMPTY[status][0]} title={EMPTY[status][1]}
            action={<Link to="/discover" className="rounded-full bg-primary px-5 py-2.5 font-bold text-surface">Go to Discover</Link>}>
            {EMPTY[status][2]}
          </EmptyState>
        ) : (
          <div className="flex flex-col gap-6">
            <ul className="flex flex-col gap-3">
              {data.entries.items.map((e) => (
                <EntryRow key={e.id} entry={e} onChanged={reload} />
              ))}
            </ul>
            <Pagination page={data.entries.page} totalPages={data.entries.totalPages} onChange={(p) => setSp({ shelf: status, page: p })} />
          </div>
        )}
      </section>
    </div>
  )
}
