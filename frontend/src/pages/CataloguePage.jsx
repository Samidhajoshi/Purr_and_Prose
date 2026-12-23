import { useEffect, useMemo, useState } from 'react'
import { useSearchParams } from 'react-router-dom'
import { Search, SlidersHorizontal, X } from 'lucide-react'
import { booksApi } from '../api/books'
import { useDebounce, useLoader } from '../lib/hooks'
import { LENGTHS, LEVELS, SORTS } from '../lib/constants'
import BookCard from '../components/books/BookCard'
import CatLoader from '../components/ui/CatLoader'
import EmptyState from '../components/ui/EmptyState'
import Pagination from '../components/ui/Pagination'
import Select from '../components/ui/Select'
import Button from '../components/ui/Button'

const FILTER_KEYS = ['searchIn', 'level', 'length', 'minRating', 'yearFrom', 'yearTo', 'readStatus', 'sort']

/** Read the whole search state from the URL, so searches are shareable and the back button works. */
function readParams(sp) {
  const f = { q: sp.get('q') ?? '', genre: sp.getAll('genre'), page: Number(sp.get('page') ?? 0) }
  FILTER_KEYS.forEach((k) => (f[k] = sp.get(k)))
  return f
}

export default function CataloguePage() {
  const [searchParams, setSearchParams] = useSearchParams()
  const filters = useMemo(() => readParams(searchParams), [searchParams])
  const [text, setText] = useState(filters.q)
  const debouncedText = useDebounce(text, 350)
  const [showFilters, setShowFilters] = useState(false)
  const genres = useLoader(() => booksApi.genres(), [])

  const update = (changes, { resetPage = true } = {}) => {
    const next = { ...filters, ...changes, ...(resetPage ? { page: 0 } : {}) }
    const sp = new URLSearchParams()
    Object.entries(next).forEach(([k, v]) => {
      if (Array.isArray(v)) v.forEach((x) => sp.append(k, x))
      else if (v !== null && v !== '' && !(k === 'page' && v === 0)) sp.set(k, v)
    })
    setSearchParams(sp, { replace: changes.q !== undefined })
  }

  // Keep the box in step when the URL changes from outside (back button, cleared filters).
  useEffect(() => {
    if (filters.q !== text.trim()) setText(filters.q)
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [filters.q])

  // Push the debounced search box into the URL.
  useEffect(() => {
    if (debouncedText.trim() !== filters.q) update({ q: debouncedText.trim() })
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [debouncedText])

  const results = useLoader(({ signal }) => booksApi.list({ ...filters, size: 18 }, { signal }), [searchParams.toString()])

  const toggleGenre = (slug) =>
    update({ genre: filters.genre.includes(slug) ? filters.genre.filter((g) => g !== slug) : [...filters.genre, slug] })

  const activeCount = FILTER_KEYS.filter((k) => k !== 'sort' && k !== 'searchIn' && filters[k]).length + filters.genre.length
  const clearAll = () => {
    setText('')
    setSearchParams(new URLSearchParams())
  }

  return (
    <div className="flex flex-col gap-6">
      <header>
        <h1 className="text-3xl font-bold sm:text-4xl">Discover</h1>
        <p className="text-secondary">Wander the shelves, or ask for something specific.</p>
      </header>

      {/* search bar */}
      <div className="paper flex flex-col gap-3 p-3 sm:flex-row sm:items-center">
        <label className="relative flex flex-1 items-center">
          <span className="sr-only">Search books</span>
          <Search className="pointer-events-none absolute left-4 size-5 text-secondary" aria-hidden="true" />
          <input
            type="search"
            value={text}
            onChange={(e) => setText(e.target.value)}
            placeholder="Title, author or ISBN…"
            className="w-full rounded-full border-2 border-transparent bg-surface py-3 pr-4 pl-12 font-semibold text-primary placeholder:text-secondary/70 focus:border-accent focus:outline-none"
          />
        </label>
        <div className="flex gap-2">
          <Select
            label="Search in"
            className="min-w-32"
            value={filters.searchIn ?? 'ALL'}
            onChange={(v) => update({ searchIn: v === 'ALL' ? null : v })}
            options={[['ALL', 'Everything'], ['TITLE', 'Title'], ['AUTHOR', 'Author'], ['ISBN', 'ISBN']]}
          />
          <Select
            label="Sort by"
            className="min-w-36"
            value={filters.sort ?? (filters.q ? 'RELEVANCE' : 'POPULARITY')}
            onChange={(v) => update({ sort: v })}
            options={Object.entries(SORTS).filter(([k]) => k !== 'RELEVANCE' || filters.q)}
          />
        </div>
        <Button
          variant="secondary"
          className="sm:self-end"
          onClick={() => setShowFilters((s) => !s)}
          aria-expanded={showFilters}
          aria-controls="filters"
        >
          <SlidersHorizontal className="size-4" aria-hidden="true" />
          Filters{activeCount > 0 && ` (${activeCount})`}
        </Button>
      </div>

      {/* genre chips */}
      {genres.data && (
        <div className="flex flex-wrap gap-2" role="group" aria-label="Filter by genre">
          {genres.data.map((g) => {
            const on = filters.genre.includes(g.slug)
            return (
              <button
                key={g.slug}
                onClick={() => toggleGenre(g.slug)}
                aria-pressed={on}
                className={`rounded-full border-2 px-3 py-1 text-sm font-bold transition ${
                  on ? 'border-primary bg-primary text-surface' : 'border-accent bg-white/60 text-primary hover:bg-petal'
                }`}
              >
                {g.name}
              </button>
            )
          })}
        </div>
      )}

      {showFilters && (
        <section id="filters" aria-label="More filters" className="paper grid animate-page-in gap-4 p-4 sm:grid-cols-2 lg:grid-cols-4">
          <Select
            label="Reading level"
            value={filters.level}
            onChange={(v) => update({ level: v })}
            options={[['', 'Any level'], ...Object.entries(LEVELS).map(([k, v]) => [k, v.label])]}
          />
          <Select
            label="Length"
            value={filters.length}
            onChange={(v) => update({ length: v })}
            options={[['', 'Any length'], ...Object.entries(LENGTHS).filter(([k]) => k !== 'ANY').map(([k, v]) => [k, `${v.label} (${v.hint})`])]}
          />
          <Select
            label="Rating"
            value={filters.minRating}
            onChange={(v) => update({ minRating: v })}
            options={[['', 'Any rating'], ['4.5', '4.5 ★ and up'], ['4', '4 ★ and up'], ['3.5', '3.5 ★ and up'], ['3', '3 ★ and up']]}
          />
          <Select
            label="My reading"
            value={filters.readStatus}
            onChange={(v) => update({ readStatus: v })}
            options={[['', 'All books'], ['UNREAD', 'Hide books I have read'], ['READ', 'Only books I have read']]}
          />
          <YearField label="Published from" value={filters.yearFrom} onCommit={(v) => update({ yearFrom: v })} />
          <YearField label="Published until" value={filters.yearTo} onCommit={(v) => update({ yearTo: v })} />
          <div className="flex items-end sm:col-span-2 lg:col-span-2">
            <Button variant="ghost" onClick={clearAll} disabled={activeCount === 0 && !filters.q}>
              <X className="size-4" aria-hidden="true" /> Clear everything
            </Button>
          </div>
        </section>
      )}

      {/* results */}
      <section aria-live="polite" aria-busy={results.loading}>
        {results.loading && !results.data ? (
          <CatLoader message="Pulling books off the shelves…" />
        ) : results.error ? (
          <EmptyState expression="sad" title="The shelves would not budge" action={<Button onClick={results.reload}>Try again</Button>}>
            {results.error.message}
          </EmptyState>
        ) : results.data.items.length === 0 ? (
          <EmptyState expression="thinking" title="No books match that, yet"
            action={<Button variant="secondary" onClick={clearAll}>Clear search and filters</Button>}>
            Try fewer filters, or check the spelling. ISBNs work with or without dashes.
          </EmptyState>
        ) : (
          <div className={`flex flex-col gap-6 transition-opacity ${results.loading ? 'opacity-60' : ''}`}>
            <p className="text-sm font-semibold text-secondary">
              {results.data.totalItems.toLocaleString()} book{results.data.totalItems === 1 ? '' : 's'}
              {filters.q && <> for “{filters.q}”</>}
            </p>
            <div className="grid gap-4 md:grid-cols-2 xl:grid-cols-3">
              {results.data.items.map((b) => (
                <BookCard key={b.id} book={b} />
              ))}
            </div>
            <Pagination
              page={results.data.page}
              totalPages={results.data.totalPages}
              onChange={(p) => {
                update({ page: p }, { resetPage: false })
                window.scrollTo({ top: 0, behavior: 'smooth' })
              }}
            />
          </div>
        )}
      </section>
    </div>
  )
}

function YearField({ label, value, onCommit }) {
  const [draft, setDraft] = useState(value ?? '')
  useEffect(() => setDraft(value ?? ''), [value])
  const commit = () => {
    const v = draft.trim()
    if (v === (value ?? '')) return
    if (v === '' || /^\d{1,4}$/.test(v)) onCommit(v || null)
    else setDraft(value ?? '')
  }
  return (
    <label className="flex flex-col gap-1">
      <span className="text-xs font-bold tracking-wide text-secondary uppercase">{label}</span>
      <input
        inputMode="numeric"
        placeholder="e.g. 1950"
        value={draft}
        onChange={(e) => setDraft(e.target.value)}
        onBlur={commit}
        onKeyDown={(e) => e.key === 'Enter' && commit()}
        className="rounded-xl border-2 border-secondary/15 bg-white/80 px-3 py-2 font-semibold text-primary focus:border-accent focus:ring-4 focus:ring-petal focus:outline-none"
      />
    </label>
  )
}
