import { useMemo } from 'react'
import { Link } from 'react-router-dom'
import { Compass } from 'lucide-react'
import { useAuth } from '../context/AuthContext'
import { analyticsApi, discoverApi, libraryApi, recommendationsApi } from '../api/books'
import { useLoader } from '../lib/hooks'
import { STATUSES, STATUS_ORDER } from '../lib/constants'
import MascotSays from '../components/mascot/MascotSays'
import BookCover from '../components/books/BookCover'
import EmptyState from '../components/ui/EmptyState'
import RecommendedSection from '../components/recommendations/RecommendedSection'
import BookShelfRow from '../components/home/BookShelfRow'
import GoalMeter from '../components/stats/GoalMeter'
import { GREETINGS, pick, timeOfDayGreeting } from '../components/mascot/messages'

const asItems = (shelf) => shelf?.items.map((book) => ({ book }))

/** "Because you read X": hidden until the reader has finished (or started) a book they did not dislike. */
function BecauseYouReadRow() {
  const res = useLoader(() => recommendationsApi.becauseYouRead(10), [])
  if (res.data && !res.data.seed) return null
  const seed = res.data?.seed
  const verb = res.data?.seedKind === 'READING' ? 'you are reading' : res.data?.seedKind === 'LOVED' ? 'you loved' : 'you read'
  return (
    <BookShelfRow
      id="because-you-read"
      title={seed ? <>Because {verb} <Link to={`/books/${seed.id}`} className="italic underline decoration-accent decoration-2 underline-offset-4">{seed.title}</Link></> : 'Because you read…'}
      label={seed ? `Because ${verb} ${seed.title}` : undefined}
      subtitle="Similar in story, themes and style to that book."
      loading={res.loading}
      error={res.error}
      onRetry={res.reload}
      items={res.data?.items.map(({ book, reasons }) => ({ book, note: reasons[0]?.text }))}
      empty={<p className="text-secondary">I could not find close matches for that one yet.</p>}
    />
  )
}

/**
 * Dashboard: greeting, shelf counts, reading goal, the hybrid recommendations, Continue Reading and four
 * discovery rows. Each row's subtitle states honestly what it is ranked on.
 */
export default function HomePage() {
  const { user } = useAuth()
  const line = useMemo(() => pick(GREETINGS), [])
  const reading = useLoader(() => libraryApi.list({ status: 'CURRENTLY_READING', size: 4 }), [])
  const overview = useLoader(() => analyticsApi.overview(), [])
  const genres = useLoader(() => discoverApi.favouriteGenres(12), [])
  const trending = useLoader(() => discoverApi.trending(12), [])
  const gems = useLoader(() => discoverApi.hiddenGems(12), [])
  const community = trending.data?.source === 'COMMUNITY'

  return (
    <div className="flex flex-col gap-10">
      <section className="paper flex flex-col gap-6 p-6 sm:p-8 md:flex-row md:items-center md:justify-between">
        <div>
          <p className="font-bold text-secondary">{timeOfDayGreeting()},</p>
          <h1 className="text-3xl font-bold sm:text-4xl">Hello, {user?.displayName ?? 'bookworm'}!</h1>
          <p className="mt-2 text-lg text-secondary">What adventure are we reading today?</p>
        </div>
        <MascotSays expression="happy" size={110} doily>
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
                    <meta.icon className="size-6 text-primary" aria-hidden="true" />
                    <span>
                      <span className="block font-display text-2xl font-bold">{reading.data.counts[s]}</span>
                      <span className="block text-sm font-semibold text-secondary">{meta.label}</span>
                    </span>
                  </Link>
                </li>
              )
            })}
          </ul>
        </section>
      )}

      {overview.data && (
        <section aria-label="Reading goal" className="paper p-5 sm:p-6">
          <GoalMeter goal={overview.data.goal} undatedRead={overview.data.undatedRead} compact />
          <Link to="/stats" className="mt-3 inline-block text-sm font-bold text-primary underline decoration-accent decoration-2 underline-offset-4">
            See all your reading stats
          </Link>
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
                    <span className="h-2 overflow-hidden rounded-full bg-petal" aria-label={`${progressPercent}% read`}>
                      <span className="block h-full rounded-full bg-primary" style={{ width: `${progressPercent}%` }} />
                    </span>
                  </span>
                </Link>
              </li>
            ))}
          </ul>
        ) : (
          reading.data && (
            <EmptyState expression="sleepy" title="Nothing on the nightstand"
              action={<Link to="/discover" className="inline-flex items-center gap-2 rounded-full bg-primary px-5 py-2.5 font-bold text-surface"><Compass className="size-4" aria-hidden="true" /> Find a book</Link>}>
              Mark a book as “Currently Reading” and it will wait for you here.
            </EmptyState>
          )
        )}
      </section>

      <BecauseYouReadRow />

      <BookShelfRow
        id="fav-genres"
        title="Popular in your favourite genres"
        subtitle="The most-read books in the genres you picked."
        loading={genres.loading}
        error={genres.error}
        onRetry={genres.reload}
        items={asItems(genres.data)}
        empty={
          <p className="text-secondary">
            {genres.data?.note === 'NO_FAVOURITE_GENRES'
              ? <>Pick a few favourite genres in <Link to="/preferences" className="font-bold text-primary underline">Preferences</Link> to fill this shelf.</>
              : 'You have shelved every popular book in your genres. Impressive!'}
          </p>
        }
      />

      <BookShelfRow
        id="trending"
        title={community ? 'Trending with fellow readers' : 'Popular in the catalogue'}
        badge={community ? 'Last 30 days' : null}
        subtitle={community
          ? 'Books other Purr & Prose readers shelved most in the last 30 days.'
          : 'Not enough readers have been active lately to show a real trend, so these are the most popular books overall.'}
        loading={trending.loading}
        error={trending.error}
        onRetry={trending.reload}
        items={asItems(trending.data)}
        empty={<p className="text-secondary">Nothing here yet.</p>}
      />

      <BookShelfRow
        id="hidden-gems"
        title="Hidden gems"
        subtitle="Rated highly by many readers, yet rarely talked about. Your genres come first."
        loading={gems.loading}
        error={gems.error}
        onRetry={gems.reload}
        items={asItems(gems.data)}
        empty={<p className="text-secondary">You have found every hidden gem on our shelves!</p>}
      />
    </div>
  )
}
