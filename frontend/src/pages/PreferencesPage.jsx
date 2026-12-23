import { useEffect, useState } from 'react'
import { booksApi, preferencesApi } from '../api/books'
import { useLoader } from '../lib/hooks'
import { useToast } from '../components/ui/ToastProvider'
import Button from '../components/ui/Button'
import CatLoader from '../components/ui/CatLoader'
import EmptyState from '../components/ui/EmptyState'
import CatMascot from '../components/mascot/CatMascot'
import { AuthorPicker, GenrePicker, LengthAndGoals, LevelPicker, toPreferencesBody } from '../components/preferences/Pickers'

function Section({ title, hint, children }) {
  return (
    <section className="paper flex flex-col gap-4 p-5 sm:p-6">
      <div>
        <h2 className="text-xl font-bold">{title}</h2>
        {hint && <p className="text-sm text-secondary">{hint}</p>}
      </div>
      {children}
    </section>
  )
}

export default function PreferencesPage() {
  const toast = useToast()
  const loaded = useLoader(() => Promise.all([preferencesApi.get(), booksApi.genres()]), [])
  const [state, setState] = useState(null)
  const [saved, setSaved] = useState(null)
  const [error, setError] = useState('')
  const [saving, setSaving] = useState(false)

  useEffect(() => {
    if (!loaded.data) return
    const [p] = loaded.data
    const initial = {
      readingLevel: p.readingLevel,
      genreIds: p.favouriteGenres.map((g) => g.id),
      authors: p.favouriteAuthors,
      preferredLength: p.preferredLength,
      yearlyGoalBooks: p.yearlyGoalBooks,
      readingGoalNote: p.readingGoalNote ?? '',
      strictLevelFilter: p.strictLevelFilter,
    }
    setState(initial)
    setSaved(JSON.stringify(initial))
  }, [loaded.data])

  if (loaded.loading || !state) {
    return loaded.error ? (
      <EmptyState expression="sad" title="Could not load your preferences" action={<Button onClick={loaded.reload}>Try again</Button>}>
        {loaded.error.message}
      </EmptyState>
    ) : (
      <CatLoader message="Fetching your reading profile…" />
    )
  }

  const set = (k) => (v) => setState((s) => ({ ...s, [k]: v }))
  const dirty = JSON.stringify(state) !== saved

  const save = async () => {
    setError('')
    if (!state.readingLevel) return setError('Please pick a reading level.')
    if (state.genreIds.length === 0) return setError('Please keep at least one favourite genre.')
    setSaving(true)
    try {
      const p = await preferencesApi.update(toPreferencesBody(state))
      // Typed author names now have ids; keep the form in step with the server.
      const next = { ...state, authors: p.favouriteAuthors }
      setState(next)
      setSaved(JSON.stringify(next))
      toast.success('Preferences saved. Your recommendations will follow your new tastes.')
    } catch (err) {
      setError(err.message)
    } finally {
      setSaving(false)
    }
  }

  return (
    <div className="flex flex-col gap-6 pb-24">
      <header className="flex items-center gap-4">
        <CatMascot expression="thinking" size={90} />
        <div>
          <h1 className="text-3xl font-bold sm:text-4xl">Reading preferences</h1>
          <p className="text-secondary">Tastes change. Tell Purrcival what you are in the mood for.</p>
        </div>
      </header>
      <Section title="Reading level">
        <LevelPicker value={state.readingLevel} onChange={set('readingLevel')} />
      </Section>
      <Section title="Favourite genres" hint="Pick as many as you like.">
        <GenrePicker genres={loaded.data[1]} selected={state.genreIds} onChange={set('genreIds')} />
      </Section>
      <Section title="Favourite authors">
        <AuthorPicker value={state.authors} onChange={set('authors')} />
      </Section>
      <Section title="Length and goals">
        <LengthAndGoals value={state} onChange={setState} />
      </Section>

      {/* sticky save bar */}
      <div className="fixed inset-x-0 bottom-0 z-20 border-t border-secondary/10 bg-surface/95 backdrop-blur">
        <div className="mx-auto flex max-w-6xl items-center justify-end gap-4 px-4 py-3 sm:px-6">
          {error && <p role="alert" className="text-sm font-semibold text-danger">{error}</p>}
          {!error && dirty && <p className="text-sm text-secondary">You have unsaved changes.</p>}
          <Button onClick={save} loading={saving} disabled={!dirty}>
            Save preferences
          </Button>
        </div>
      </div>
    </div>
  )
}
