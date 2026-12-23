import { recommendationsApi } from '../../api/books'
import { useLoader } from '../../lib/hooks'
import BookCard from '../books/BookCard'
import MascotSays from '../mascot/MascotSays'
import { ReasonList, SIGNAL_LABELS } from './Reasons'

/** "Why you might like this": the engine's explanation for this one book and this reader. */
export function WhyThisBook({ bookId }) {
  const { data, error, loading } = useLoader(() => recommendationsApi.explain(bookId), [bookId])
  if (loading || error || !data) return null // an explanation is a bonus; never block the page on it
  return (
    <section aria-labelledby="why" className="flex flex-col gap-3 rounded-2xl bg-highlight/40 p-4">
      <h2 id="why" className="text-lg font-bold">Why you might like it</h2>
      <ReasonList reasons={data.reasons} />
      <details className="text-sm text-secondary">
        <summary className="cursor-pointer font-bold hover:text-primary">How this was scored</summary>
        <dl className="mt-2 grid grid-cols-[1fr_auto] gap-x-4 gap-y-1">
          {Object.entries(SIGNAL_LABELS).map(([key, label]) => (
            <div key={key} className="contents">
              <dt>{label}</dt>
              <dd className="text-right font-bold text-primary tabular-nums">{Math.round((data.signals[key] ?? 0) * 100)}%</dd>
            </div>
          ))}
        </dl>
        <p className="mt-2">Each signal is scaled from 0% to 100% and then weighted. A reason is shown only when its signal really contributed.</p>
      </details>
    </section>
  )
}

/** Books like this one: text similarity plus what readers of this book also enjoyed. */
export function SimilarBooks({ bookId }) {
  const { data, error, loading } = useLoader(() => recommendationsApi.similar(bookId, 6), [bookId])
  return (
    <section aria-labelledby="similar-books" className="flex flex-col gap-4">
      <h2 id="similar-books" className="text-2xl font-bold">Similar books</h2>
      {loading && !data && <p className="text-secondary" role="status">Sniffing out similar books…</p>}
      {error && (
        <MascotSays expression="sleepy" size={90}>
          <p>{error.status === 503 ? 'Our recommendation cat is napping. Similar books will be back soon.' : 'Similar books could not be loaded.'}</p>
        </MascotSays>
      )}
      {data?.length > 0 && (
        <ul className="grid gap-4 md:grid-cols-2 xl:grid-cols-3">
          {data.map(({ book, reasons }) => (
            <li key={book.id} className="flex">
              <BookCard book={book} reasons={reasons} />
            </li>
          ))}
        </ul>
      )}
    </section>
  )
}
