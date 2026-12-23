import { Link, useNavigate, useParams } from 'react-router-dom'
import { ArrowLeft, ExternalLink } from 'lucide-react'
import { booksApi } from '../api/books'
import { useLoader } from '../lib/hooks'
import BookCover from '../components/books/BookCover'
import BookCard from '../components/books/BookCard'
import LevelBadge from '../components/books/LevelBadge'
import { RatingDisplay } from '../components/books/StarRating'
import { ShelfButtons, ShelfDetails } from '../components/library/ShelfEditor'
import CatLoader from '../components/ui/CatLoader'
import EmptyState from '../components/ui/EmptyState'
import Button from '../components/ui/Button'
import LevelAdminPanel from '../components/admin/LevelAdminPanel'
import { SimilarBooks, WhyThisBook } from '../components/recommendations/BookInsights'
import { useAuth } from '../context/AuthContext'

function Fact({ label, children }) {
  if (children == null || children === '') return null
  return (
    <div>
      <dt className="text-xs font-bold tracking-wide text-secondary uppercase">{label}</dt>
      <dd className="font-semibold text-primary">{children}</dd>
    </div>
  )
}

export default function BookDetailPage() {
  const { id } = useParams()
  const navigate = useNavigate()
  const { user } = useAuth()
  const { data: book, error, loading, setData } = useLoader(() => booksApi.get(id), [id])

  if (loading && !book) return <CatLoader message="Finding that book on the shelf…" />
  if (error) {
    return (
      <EmptyState expression={error.status === 404 ? 'surprised' : 'sad'}
        title={error.status === 404 ? 'That book has wandered off' : 'Something went wrong'}
        action={<Button onClick={() => navigate('/discover')}>Back to Discover</Button>}>
        {error.status === 404 ? 'It is not in our catalogue.' : error.message}
      </EmptyState>
    )
  }

  const setEntry = (libraryEntry) => setData((b) => ({ ...b, libraryEntry }))
  const setLevel = (readingLevel) => setData((b) => ({ ...b, readingLevel }))

  return (
    <article className="flex flex-col gap-10">
      <button onClick={() => navigate(-1)} className="flex w-fit items-center gap-1 rounded-full px-3 py-1 font-bold text-secondary hover:bg-blush/70">
        <ArrowLeft className="size-4" aria-hidden="true" /> Back
      </button>

      <div className="grid gap-8 md:grid-cols-[240px_1fr] lg:grid-cols-[260px_1fr_300px]">
        <BookCover book={book} className="mx-auto w-48 md:w-full" />

        <div className="flex flex-col gap-4">
          <div>
            <h1 className="text-3xl leading-tight font-bold sm:text-4xl">{book.title}</h1>
            {book.subtitle && <p className="mt-1 font-display text-xl text-secondary italic">{book.subtitle}</p>}
            <p className="mt-2 text-lg font-semibold text-secondary">
              by{' '}
              {book.authors.map((a, i) => (
                <span key={a.id}>
                  {i > 0 && ', '}
                  <Link to={`/discover?q=${encodeURIComponent(a.name)}&searchIn=AUTHOR`} className="underline decoration-accent decoration-2 underline-offset-4 hover:text-primary">
                    {a.name}
                  </Link>
                </span>
              ))}
            </p>
          </div>
          <div className="flex flex-wrap items-center gap-3">
            <RatingDisplay value={book.averageRating} count={book.ratingsCount} />
            <LevelBadge level={book.readingLevel} detailed />
          </div>
          <ul className="flex flex-wrap gap-2" aria-label="Genres">
            {book.genres.map((g) => (
              <li key={g.id}>
                <Link to={`/discover?genre=${g.slug}`} className="rounded-full bg-blush/70 px-3 py-1 text-sm font-bold text-primary hover:bg-blush">
                  {g.name}
                </Link>
              </li>
            ))}
          </ul>
          <div className="max-w-prose space-y-3 text-primary/90 leading-relaxed">
            {(book.description ?? '').split(/\n{2,}/).map((para, i) => (
              <p key={i}>{para}</p>
            ))}
          </div>
          <dl className="grid grid-cols-2 gap-4 rounded-2xl bg-white/50 p-4 sm:grid-cols-3">
            <Fact label="First published">{book.publicationYear}</Fact>
            <Fact label="Pages">{book.pageCount}</Fact>
            <Fact label="Publisher">{book.publisher}</Fact>
            <Fact label="ISBN-13">{book.isbn13}</Fact>
            <Fact label="ISBN-10">{book.isbn10}</Fact>
            <Fact label="Language">{book.languageCode === 'en' ? 'English' : book.languageCode}</Fact>
          </dl>
          {book.openLibraryUrl && (
            <a href={book.openLibraryUrl} target="_blank" rel="noreferrer" className="flex w-fit items-center gap-1 text-sm font-bold text-secondary hover:text-primary">
              View on Open Library <ExternalLink className="size-3.5" aria-hidden="true" />
            </a>
          )}
        </div>

        <aside className="paper flex h-fit flex-col gap-4 p-5 md:col-span-2 lg:col-span-1" aria-label="Your library">
          <h2 className="text-xl font-bold">On your shelves</h2>
          <ShelfButtons bookId={book.id} entry={book.libraryEntry} onChange={setEntry} />
          {book.libraryEntry ? (
            <ShelfDetails key={`${book.libraryEntry.id}-${book.libraryEntry.status}`} entry={book.libraryEntry} onSaved={setEntry} onRemoved={() => setEntry(null)} />
          ) : (
            <p className="text-sm text-secondary">Pick a shelf to start tracking this book.</p>
          )}
        </aside>
      </div>

      <div className="grid gap-6 lg:grid-cols-2">
        <WhyThisBook key={`why-${book.id}-${book.libraryEntry?.status ?? 'none'}`} bookId={book.id} />
        {user?.role === 'ADMIN' && <LevelAdminPanel key={`admin-${book.id}`} book={book} onLevelChange={setLevel} />}
      </div>

{book.moreByAuthors.length > 0 && (
        <section aria-labelledby="more-by" className="flex flex-col gap-4">
          <h2 id="more-by" className="text-2xl font-bold">More by {book.authors[0]?.name}</h2>
          <ul className="grid gap-4 md:grid-cols-2 xl:grid-cols-3">
            {book.moreByAuthors.map((b) => (
              <li key={b.id} className="flex"><BookCard book={b} /></li>
            ))}
          </ul>
        </section>
      )}

      <SimilarBooks bookId={book.id} />
    </article>
  )
}
