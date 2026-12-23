import { useState } from 'react'
import { Link } from 'react-router-dom'
import { RefreshCw } from 'lucide-react'
import { recommendationsApi } from '../../api/books'
import { useLoader } from '../../lib/hooks'
import BookCard from '../books/BookCard'
import MascotSays from '../mascot/MascotSays'
import Button from '../ui/Button'

function CardSkeleton() {
  return (
    <div className="paper flex animate-pulse gap-4 p-4" aria-hidden="true">
      <div className="h-36 w-24 rounded-lg bg-lilac sm:w-28" />
      <div className="flex flex-1 flex-col gap-2 pt-1">
        <div className="h-5 w-3/4 rounded bg-lilac" />
        <div className="h-4 w-1/2 rounded bg-blush" />
        <div className="h-4 w-full rounded bg-parchment" />
        <div className="h-4 w-5/6 rounded bg-parchment" />
      </div>
    </div>
  )
}

/** "Recommended for you": the hybrid engine's ranking, each card carrying its strongest reason. */
export default function RecommendedSection() {
  const [includeRead, setIncludeRead] = useState(false)
  const feed = useLoader(() => recommendationsApi.feed({ limit: 9, includeRead }), [includeRead])
  const items = feed.data?.items ?? []

  return (
    <section aria-labelledby="for-you" className="flex flex-col gap-4">
      <div className="flex flex-wrap items-end justify-between gap-3">
        <div>
          <h2 id="for-you" className="text-2xl font-bold">Recommended for you</h2>
          <p className="text-plum-soft">Picked from what you have read, rated and told us you love.</p>
        </div>
        <label className="flex cursor-pointer items-center gap-2 text-sm font-semibold text-plum-soft">
          <input type="checkbox" checked={includeRead} onChange={(e) => setIncludeRead(e.target.checked)}
            className="size-4 accent-plum" />
          Include books I have read
        </label>
      </div>

      {feed.loading && !feed.data && (
        <div className="grid gap-4 md:grid-cols-2 xl:grid-cols-3" role="status" aria-label="Loading recommendations">
          {[0, 1, 2].map((i) => <CardSkeleton key={i} />)}
        </div>
      )}

      {feed.error && (
        <MascotSays expression="sleepy" size={100}>
          <p className="font-semibold">
            {feed.error.status === 503 ? 'Our recommendation cat is napping right now.' : 'I could not fetch your recommendations.'}
          </p>
          <Button variant="secondary" onClick={feed.reload} className="mt-2">
            <RefreshCw className="size-4" aria-hidden="true" /> Try again
          </Button>
        </MascotSays>
      )}

      {feed.data && items.length === 0 && (
        <MascotSays expression="thinking" size={100}>
          <p>You have read everything I would suggest! <Link to="/discover" className="font-bold underline">Explore the catalogue</Link> and rate a few books so I can learn more.</p>
        </MascotSays>
      )}

      {items.length > 0 && (
        <ul className={`grid gap-4 md:grid-cols-2 xl:grid-cols-3 ${feed.loading ? 'opacity-60' : ''}`}>
          {items.map(({ book, reasons }) => (
            <li key={book.id} className="flex">
              <BookCard book={book} reasons={reasons} />
            </li>
          ))}
        </ul>
      )}
    </section>
  )
}
