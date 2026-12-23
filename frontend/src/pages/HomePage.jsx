import { useMemo } from 'react'
import { Link } from 'react-router-dom'
import { Compass } from 'lucide-react'
import { useAuth } from '../context/AuthContext'
import { libraryApi } from '../api/books'
import { useLoader } from '../lib/hooks'
import { STATUSES, STATUS_ORDER } from '../lib/constants'
import MascotSays from '../components/mascot/MascotSays'
import BookCover from '../components/books/BookCover'
import EmptyState from '../components/ui/EmptyState'
import RecommendedSection from '../components/recommendations/RecommendedSection'
import { GREETINGS, pick, timeOfDayGreeting } from '../components/mascot/messages'

/**
 * Dashboard: greeting, shelf counts, recommendations and Continue Reading.
 * Goals and the other discovery rows (trending, hidden gems…) arrive in phase 4.
 */
export default function HomePage() {
  const { user } = useAuth()
  const line = useMemo(() => pick(GREETINGS), [])
  const reading = useLoader(() => libraryApi.list({ status: 'CURRENTLY_READING', size: 4 }), [])

  return (
    <div className="flex flex-col gap-10">
      <section className="paper flex flex-col gap-6 p-6 sm:p-8 md:flex-row md:items-center md:justify-between">
        <div>
          <p className="font-bold text-cocoa">{timeOfDayGreeting()},</p>
          <h1 className="text-3xl font-bold sm:text-4xl">Hello, {user?.displayName ?? 'bookworm'}!</h1>
          <p className="mt-2 text-lg text-plum-soft">What adventure are we reading today?</p>
        </div>
        <MascotSays expression="happy" size={110}>
          <p className="font-display italic">{line}</p>
        </MascotSays>
      </section>

      {reading.data && (
        <section aria-labelledby="shelves" className="flex flex-col gap-3">
          <h2 id="shelves" className="sr-only">Your shelves</h2>
          <ul className="grid grid-cols-2 gap-3 sm:grid-cols-4">
            {STATUS_ORDER.map((s) => {
              const meta = STATUSES[s]
              return (
                <li key={s}>
                  <Link to={`/library?shelf=${s}`} className={`flex items-center gap-3 rounded-2xl p-4 transition hover:-translate-y-0.5 ${meta.tint}`}>
                    <meta.icon className="size-6 text-plum" aria-hidden="true" />
                    <span>
                      <span className="block font-display text-2xl font-bold">{reading.data.counts[s]}</span>
                      <span className="block text-sm font-semibold text-plum-soft">{meta.label}</span>
                    </span>
                  </Link>
                </li>
              )
            })}
          </ul>
        </section>
      )}

      <RecommendedSection />

      <section aria-labelledby="continue" className="flex flex-col gap-4">
        <h2 id="continue" className="text-2xl font-bold">Continue reading</h2>
        {reading.data?.entries.items.length ? (
          <ul className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
            {reading.data.entries.items.map(({ id, book, progressPercent }) => (
              <li key={id}>
                <Link to={`/books/${book.id}`} className="paper flex gap-3 p-3 transition hover:-translate-y-1 hover:shadow-[var(--shadow-lift)]">
                  <BookCover book={book} size="sm" className="w-16 shrink-0" />
                  <span className="flex min-w-0 flex-col justify-center gap-2">
                    <span className="font-display font-bold leading-snug line-clamp-2">{book.title}</span>
                    <span className="h-2 overflow-hidden rounded-full bg-lilac" aria-label={`${progressPercent}% read`}>
                      <span className="block h-full rounded-full bg-plum" style={{ width: `${progressPercent}%` }} />
                    </span>
                  </span>
                </Link>
              </li>
            ))}
          </ul>
        ) : (
          reading.data && (
            <EmptyState expression="sleepy" title="Nothing on the nightstand"
              action={<Link to="/discover" className="inline-flex items-center gap-2 rounded-full bg-plum px-5 py-2.5 font-bold text-cream"><Compass className="size-4" aria-hidden="true" /> Find a book</Link>}>
              Mark a book as “Currently Reading” and it will wait for you here.
            </EmptyState>
          )
        )}
      </section>
    </div>
  )
}
