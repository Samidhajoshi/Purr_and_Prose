import { useEffect, useId, useRef, useState } from 'react'
import { Check, Plus, Search, X } from 'lucide-react'
import { booksApi } from '../../api/books'
import { useDebounce } from '../../lib/hooks'
import { LENGTHS, LEVELS } from '../../lib/constants'
import BookCover from '../books/BookCover'
import { StarInput } from '../books/StarRating'

/* ------------------------------------------------------------------ reading level */
export function LevelPicker({ value, onChange }) {
  return (
    <div role="radiogroup" aria-label="Reading level" className="grid gap-3 sm:grid-cols-3">
      {Object.entries(LEVELS).map(([key, meta]) => {
        const on = value === key
        return (
          <button
            key={key}
            type="button"
            role="radio"
            aria-checked={on}
            onClick={() => onChange(key)}
            className={`flex flex-col items-start gap-2 rounded-2xl border-2 p-4 text-left transition hover:-translate-y-0.5 ${
              on ? 'border-primary bg-petal shadow-[var(--shadow-book)]' : 'border-secondary/15 bg-white/70 hover:border-accent'
            }`}
          >
            <span className="flex gap-1" aria-hidden="true">
              {[1, 2, 3].map((d) => (
                <span key={d} className={`size-3 rounded-full ${d <= meta.dots ? 'bg-primary' : 'bg-primary/15'}`} />
              ))}
            </span>
            <span className="font-display text-xl font-bold">{meta.label}</span>
            <span className="text-sm text-secondary">{meta.blurb}</span>
          </button>
        )
      })}
    </div>
  )
}

/* ------------------------------------------------------------------ genres */
export function GenrePicker({ genres, selected, onChange }) {
  const toggle = (id) => onChange(selected.includes(id) ? selected.filter((g) => g !== id) : [...selected, id])
  return (
    <div className="flex flex-wrap gap-2" role="group" aria-label="Favourite genres">
      {genres.map((g) => {
        const on = selected.includes(g.id)
        return (
          <button
            key={g.id}
            type="button"
            aria-pressed={on}
            onClick={() => toggle(g.id)}
            className={`flex items-center gap-1.5 rounded-full border-2 px-4 py-2 font-bold transition ${
              on ? 'border-primary bg-primary text-surface' : 'border-accent bg-white/70 text-primary hover:bg-petal'
            }`}
          >
            {on && <Check className="size-4" aria-hidden="true" />}
            {g.name}
          </button>
        )
      })}
    </div>
  )
}

/* ------------------------------------------------------------------ authors */
/**
 * Autocomplete over catalogue authors; pressing Enter on text that matches nothing adds it as a typed name.
 * Value: [{ id?, name }] (id present for catalogue authors).
 */
export function AuthorPicker({ value, onChange }) {
  const [text, setText] = useState('')
  const [suggestions, setSuggestions] = useState([])
  const [active, setActive] = useState(-1)
  const q = useDebounce(text.trim(), 250)
  const listId = useId()

  useEffect(() => {
    if (q.length < 2) {
      setSuggestions([])
      return
    }
    const controller = new AbortController()
    booksApi.suggestAuthors(q, { signal: controller.signal }).then(setSuggestions).catch(() => {})
    return () => controller.abort()
  }, [q])

  const has = (a) => value.some((v) => (a.id ? v.id === a.id : v.name.toLowerCase() === a.name.toLowerCase()))
  const add = (a) => {
    if (!has(a) && value.length < 30) onChange([...value, a])
    setText('')
    setSuggestions([])
    setActive(-1)
  }

  const onKeyDown = (e) => {
    if (e.key === 'ArrowDown') {
      e.preventDefault()
      setActive((i) => Math.min(i + 1, suggestions.length - 1))
    } else if (e.key === 'ArrowUp') {
      e.preventDefault()
      setActive((i) => Math.max(i - 1, -1))
    } else if (e.key === 'Enter') {
      e.preventDefault()
      if (active >= 0 && suggestions[active]) add(suggestions[active])
      else if (text.trim().length >= 2) add({ name: text.trim() })
    } else if (e.key === 'Escape') {
      setSuggestions([])
    }
  }

  return (
    <div className="flex flex-col gap-3">
      <div className="relative">
        <Search className="pointer-events-none absolute top-3.5 left-4 size-5 text-secondary" aria-hidden="true" />
        <input
          role="combobox"
          aria-expanded={suggestions.length > 0}
          aria-controls={listId}
          aria-activedescendant={active >= 0 ? `${listId}-${active}` : undefined}
          aria-label="Search for an author"
          value={text}
          onChange={(e) => setText(e.target.value)}
          onKeyDown={onKeyDown}
          placeholder="Start typing a name, e.g. Agatha Christie"
          className="w-full rounded-full border-2 border-secondary/15 bg-white/80 py-3 pr-4 pl-12 font-semibold text-primary focus:border-accent focus:ring-4 focus:ring-petal focus:outline-none"
        />
        {(suggestions.length > 0 || q.length >= 2) && text && (
          <ul id={listId} role="listbox" className="paper absolute inset-x-0 top-full z-20 mt-2 max-h-64 overflow-auto p-1">
            {suggestions.map((a, i) => (
              <li
                key={a.id}
                id={`${listId}-${i}`}
                role="option"
                aria-selected={i === active}
                onMouseDown={(e) => {
                  e.preventDefault()
                  add(a)
                }}
                className={`flex cursor-pointer items-center justify-between rounded-xl px-3 py-2 ${i === active ? 'bg-petal' : 'hover:bg-blush/60'}`}
              >
                <span className="font-semibold">{a.name}</span>
                <span className="text-xs text-secondary">{a.bookCount} book{a.bookCount === 1 ? '' : 's'} here</span>
              </li>
            ))}
            {text.trim().length >= 2 && !suggestions.some((s) => s.name.toLowerCase() === text.trim().toLowerCase()) && (
              <li
                role="option"
                aria-selected={false}
                onMouseDown={(e) => {
                  e.preventDefault()
                  add({ name: text.trim() })
                }}
                className="flex cursor-pointer items-center gap-2 rounded-xl px-3 py-2 text-secondary hover:bg-blush/60"
              >
                <Plus className="size-4" aria-hidden="true" /> Add “{text.trim()}”
              </li>
            )}
          </ul>
        )}
      </div>
      {value.length > 0 && (
        <ul className="flex flex-wrap gap-2" aria-label="Chosen authors">
          {value.map((a) => (
            <li key={a.id ?? a.name} className="flex items-center gap-1 rounded-full bg-petal py-1 pr-1 pl-3 font-semibold">
              {a.name}
              <button
                type="button"
                onClick={() => onChange(value.filter((v) => v !== a))}
                aria-label={`Remove ${a.name}`}
                className="rounded-full p-1 hover:bg-white/70"
              >
                <X className="size-3.5" />
              </button>
            </li>
          ))}
        </ul>
      )}
    </div>
  )
}

/* ------------------------------------------------------------------ books already read */
/** Value: [{ book, rating }] */
export function ReadBooksPicker({ value, onChange }) {
  const [text, setText] = useState('')
  const [results, setResults] = useState([])
  const [loading, setLoading] = useState(false)
  const q = useDebounce(text.trim(), 300)
  const inputRef = useRef(null)

  useEffect(() => {
    if (q.length < 2) {
      setResults([])
      return
    }
    const controller = new AbortController()
    setLoading(true)
    booksApi
      .list({ q, size: 6 }, { signal: controller.signal })
      .then((page) => setResults(page.items))
      .catch(() => {})
      .finally(() => !controller.signal.aborted && setLoading(false))
    return () => controller.abort()
  }, [q])

  const chosen = new Set(value.map((v) => v.book.id))
  const add = (book) => {
    if (!chosen.has(book.id)) onChange([...value, { book, rating: null }])
    setText('')
    inputRef.current?.focus()
  }

  return (
    <div className="flex flex-col gap-4">
      <div className="relative">
        <Search className="pointer-events-none absolute top-3.5 left-4 size-5 text-secondary" aria-hidden="true" />
        <input
          ref={inputRef}
          type="search"
          aria-label="Search for a book you have read"
          value={text}
          onChange={(e) => setText(e.target.value)}
          placeholder="Search by title, author or ISBN"
          className="w-full rounded-full border-2 border-secondary/15 bg-white/80 py-3 pr-4 pl-12 font-semibold text-primary focus:border-accent focus:ring-4 focus:ring-petal focus:outline-none"
        />
      </div>
      {q.length >= 2 && (
        <ul className="grid gap-2 sm:grid-cols-2" aria-live="polite" aria-busy={loading}>
          {results.map((b) => (
            <li key={b.id}>
              <button
                type="button"
                onClick={() => add(b)}
                disabled={chosen.has(b.id)}
                className="flex w-full items-center gap-3 rounded-2xl border-2 border-secondary/10 bg-white/70 p-2 text-left transition hover:border-accent disabled:opacity-50"
              >
                <BookCover book={b} size="sm" className="w-10 shrink-0" />
                <span className="min-w-0 flex-1">
                  <span className="block font-bold line-clamp-1">{b.title}</span>
                  <span className="block text-sm text-secondary line-clamp-1">{b.authors.map((a) => a.name).join(', ')}</span>
                </span>
                {chosen.has(b.id) ? <Check className="size-5 text-success" aria-label="Added" /> : <Plus className="size-5" aria-hidden="true" />}
              </button>
            </li>
          ))}
          {!loading && results.length === 0 && <li className="text-sm text-secondary">No matches in our catalogue yet.</li>}
        </ul>
      )}
      {value.length > 0 && (
        <ul className="flex flex-col gap-2" aria-label="Books you have read">
          {value.map(({ book, rating }, i) => (
            <li key={book.id} className="flex flex-wrap items-center gap-3 rounded-2xl bg-highlight/40 p-3">
              <BookCover book={book} size="sm" className="w-10 shrink-0" />
              <span className="min-w-0 flex-1 font-bold">{book.title}</span>
              <StarInput
                label={`Rate ${book.title} (optional)`}
                size="size-5"
                value={rating}
                onChange={(r) => onChange(value.map((v, j) => (j === i ? { ...v, rating: r } : v)))}
              />
              <button
                type="button"
                onClick={() => onChange(value.filter((_, j) => j !== i))}
                aria-label={`Remove ${book.title}`}
                className="rounded-full p-1.5 hover:bg-white/70"
              >
                <X className="size-4" />
              </button>
            </li>
          ))}
        </ul>
      )}
    </div>
  )
}

/* ------------------------------------------------------------------ length + goals */
export function LengthAndGoals({ value, onChange }) {
  const set = (k) => (v) => onChange({ ...value, [k]: v })
  return (
    <div className="flex flex-col gap-6">
      <fieldset>
        <legend className="mb-2 font-bold">Preferred book length</legend>
        <div className="flex flex-wrap gap-2" role="radiogroup">
          {Object.entries(LENGTHS).map(([k, meta]) => (
            <button
              key={k}
              type="button"
              role="radio"
              aria-checked={value.preferredLength === k}
              onClick={() => set('preferredLength')(k)}
              className={`rounded-2xl border-2 px-4 py-2 text-left transition ${
                value.preferredLength === k ? 'border-primary bg-petal' : 'border-secondary/15 bg-white/70 hover:border-accent'
              }`}
            >
              <span className="block font-bold">{meta.label}</span>
              <span className="block text-xs text-secondary">{meta.hint}</span>
            </button>
          ))}
        </div>
      </fieldset>
      <label className="flex flex-col gap-1">
        <span className="font-bold">Books to read this year (optional)</span>
        <input
          type="number"
          min="1"
          max="1000"
          inputMode="numeric"
          value={value.yearlyGoalBooks ?? ''}
          onChange={(e) => set('yearlyGoalBooks')(e.target.value ? Math.max(1, Math.min(1000, Number(e.target.value))) : null)}
          placeholder="e.g. 12"
          className="w-40 rounded-xl border-2 border-secondary/15 bg-white/80 px-3 py-2 font-semibold text-primary focus:border-accent focus:ring-4 focus:ring-petal focus:outline-none"
        />
      </label>
      <label className="flex flex-col gap-1">
        <span className="font-bold">Any other reading goal? (optional)</span>
        <input
          maxLength={500}
          value={value.readingGoalNote ?? ''}
          onChange={(e) => set('readingGoalNote')(e.target.value)}
          placeholder="Read more non-fiction, finish one classic a month…"
          className="rounded-xl border-2 border-secondary/15 bg-white/80 px-3 py-2 text-primary focus:border-accent focus:ring-4 focus:ring-petal focus:outline-none"
        />
      </label>
      <label className="flex items-start gap-3">
        <input
          type="checkbox"
          checked={value.strictLevelFilter}
          onChange={(e) => set('strictLevelFilter')(e.target.checked)}
          className="mt-1 size-5 accent-primary"
        />
        <span>
          <span className="block font-bold">Only recommend books at my reading level</span>
          <span className="block text-sm text-secondary">Off by default: a book a level up or down can still be a wonderful surprise.</span>
        </span>
      </label>
    </div>
  )
}

/** Converts picker state into the API's UpdatePreferences body. */
export function toPreferencesBody(p) {
  return {
    readingLevel: p.readingLevel,
    preferredLength: p.preferredLength ?? 'ANY',
    yearlyGoalBooks: p.yearlyGoalBooks || null,
    readingGoalNote: p.readingGoalNote || null,
    strictLevelFilter: !!p.strictLevelFilter,
    genreIds: p.genreIds,
    authorIds: p.authors.filter((a) => a.id).map((a) => a.id),
    newAuthorNames: p.authors.filter((a) => !a.id).map((a) => a.name),
  }
}
