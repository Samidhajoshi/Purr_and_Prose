import { Link } from 'react-router-dom'
import BookCover from './BookCover'
import LevelBadge from './LevelBadge'
import { RatingDisplay } from './StarRating'
import { STATUSES } from '../../lib/constants'
import { TopReason } from '../recommendations/Reasons'

/**
 * Catalogue card. `reasons` (from the recommender) shows the strongest reason the book was suggested.
 * The whole card is one link, so keyboard users get a single tab stop per book.
 */
export default function BookCard({ book, reasons }) {
  const shelf = book.shelf ? STATUSES[book.shelf.status] : null
  return (
    <Link
      to={`/books/${book.id}`}
      className="group paper flex gap-4 p-4 transition duration-200 hover:-translate-y-1 hover:shadow-[var(--shadow-lift)] focus-visible:-translate-y-1"
    >
      <BookCover book={book} size="sm" className="w-24 shrink-0 transition duration-300 group-hover:-rotate-2 sm:w-28" />
      <div className="flex min-w-0 flex-1 flex-col gap-1.5">
        <h3 className="font-display text-lg leading-snug font-bold text-primary line-clamp-2 group-hover:underline group-hover:decoration-accent group-hover:decoration-2 group-hover:underline-offset-4">
          {book.title}
        </h3>
        <p className="text-sm font-semibold text-secondary line-clamp-1">
          {book.authors.map((a) => a.name).join(', ')}
          {book.publicationYear && <span className="font-normal text-secondary"> · {book.publicationYear}</span>}
        </p>
        <div className="flex flex-wrap items-center gap-2">
          <RatingDisplay value={book.averageRating} count={book.ratingsCount} />
          <LevelBadge level={book.readingLevel} />
        </div>
        <ul className="flex flex-wrap gap-1" aria-label="Genres">
          {book.genres.slice(0, 3).map((g) => (
            <li key={g.id} className="rounded-full bg-blush/70 px-2 py-0.5 text-xs font-semibold text-primary">
              {g.name}
            </li>
          ))}
        </ul>
        {book.shortDescription && <p className="text-sm text-secondary line-clamp-2">{book.shortDescription}</p>}
        <TopReason reasons={reasons} />
        {shelf && (
          <span className={`mt-auto inline-flex w-fit items-center gap-1 rounded-full px-2.5 py-0.5 text-xs font-bold ${shelf.tint} ${shelf.text}`}>
            <shelf.icon className="size-3.5" aria-hidden="true" />
            {book.shelf.status === 'CURRENTLY_READING' ? `Reading · ${book.shelf.progressPercent}%` : shelf.short}
          </span>
        )}
      </div>
    </Link>
  )
}
