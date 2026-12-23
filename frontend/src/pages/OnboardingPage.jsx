import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { ArrowLeft, ArrowRight, Sparkles } from 'lucide-react'
import { booksApi, preferencesApi } from '../api/books'
import { useAuth } from '../context/AuthContext'
import { useLoader } from '../lib/hooks'
import { useToast } from '../components/ui/ToastProvider'
import Button from '../components/ui/Button'
import CatLoader from '../components/ui/CatLoader'
import FloatingStars from '../components/ui/FloatingStars'
import { LaceSides } from '../components/ui/Lace'
import Logo from '../components/layout/Logo'
import MascotSays from '../components/mascot/MascotSays'
import {
  AuthorPicker, GenrePicker, LengthAndGoals, LevelPicker, ReadBooksPicker, toPreferencesBody,
} from '../components/preferences/Pickers'

const STEPS = [
  { key: 'level', title: 'How do you like to read?', mascot: 'curious',
    say: 'First things first: what kind of reading feels comfortable right now? You can change this any time.' },
  { key: 'genres', title: 'Which shelves do you wander to?', mascot: 'happy',
    say: 'Pick every genre you enjoy. More picks give me more to work with.' },
  { key: 'authors', title: 'Any favourite authors?', mascot: 'thinking',
    say: 'Tell me who you love to read. If I do not have their books yet, I will remember them anyway.' },
  { key: 'books', title: 'What have you already read?', mascot: 'reading',
    say: 'Add a few books you have finished. Rate them if you like: five stars teaches me the most!' },
  { key: 'extras', title: 'A few last details', mascot: 'sleepy',
    say: 'Optional, but helpful: how long do you like your books, and do you have a goal?' },
]

export default function OnboardingPage() {
  const { user, setUser } = useAuth()
  const navigate = useNavigate()
  const toast = useToast()
  const genres = useLoader(() => booksApi.genres(), [])
  const [step, setStep] = useState(0)
  const [error, setError] = useState('')
  const [saving, setSaving] = useState(false)
  const [state, setState] = useState({
    readingLevel: null, genreIds: [], authors: [], readBooks: [],
    preferredLength: 'ANY', yearlyGoalBooks: null, readingGoalNote: '', strictLevelFilter: false,
  })
  const set = (k) => (v) => setState((s) => ({ ...s, [k]: v }))
  const current = STEPS[step]

  const stepError = () => {
    if (current.key === 'level' && !state.readingLevel) return 'Pick the level that feels closest. It is not a test!'
    if (current.key === 'genres' && state.genreIds.length === 0) return 'Choose at least one genre so I know where to start.'
    return ''
  }

  const next = async () => {
    const problem = stepError()
    setError(problem)
    if (problem) return
    if (step < STEPS.length - 1) {
      setStep(step + 1)
      return
    }
    setSaving(true)
    try {
      const result = await preferencesApi.completeOnboarding({
        preferences: toPreferencesBody(state),
        readBooks: state.readBooks.map(({ book, rating }) => ({ bookId: book.id, rating })),
      })
      setUser(result.user)
      toast.success('Your reading profile is ready. Let us find your next chapter!')
      navigate('/home', { replace: true })
    } catch (err) {
      setError(err.message)
    } finally {
      setSaving(false)
    }
  }

  if (genres.loading) return <CatLoader fullScreen message="Setting up your reading nook…" />

  return (
    <div className="flex min-h-dvh flex-col">
      <FloatingStars />
      <LaceSides />
      <header className="mx-auto flex w-full max-w-4xl items-center justify-between px-4 py-4 sm:px-6">
        <Logo to="/onboarding" />
        <span className="text-sm font-semibold text-secondary">Hi, {user.displayName}!</span>
      </header>

      <main className="mx-auto flex w-full max-w-4xl flex-1 flex-col gap-6 px-4 pb-10 sm:px-6">
        {/* progress */}
        <ol className="flex items-center gap-2" aria-label={`Step ${step + 1} of ${STEPS.length}`}>
          {STEPS.map((s, i) => (
            <li key={s.key} className={`h-2 flex-1 rounded-full transition-colors ${i <= step ? 'bg-primary' : 'bg-petal'}`}>
              <span className="sr-only">{s.title}{i < step ? ' (done)' : i === step ? ' (current)' : ''}</span>
            </li>
          ))}
        </ol>

        <MascotSays key={current.key} expression={current.mascot} size={110} className="animate-page-in">
          <p className="font-display text-lg italic">{current.say}</p>
        </MascotSays>

        <section key={step} className="paper flex animate-page-in flex-col gap-5 p-5 sm:p-8" aria-labelledby="step-title">
          <h1 id="step-title" className="text-2xl font-bold sm:text-3xl">{current.title}</h1>

          {current.key === 'level' && <LevelPicker value={state.readingLevel} onChange={set('readingLevel')} />}
          {current.key === 'genres' &&
            (genres.data ? <GenrePicker genres={genres.data} selected={state.genreIds} onChange={set('genreIds')} />
              : <p role="alert" className="text-danger">Could not load genres: {genres.error?.message}</p>)}
          {current.key === 'authors' && <AuthorPicker value={state.authors} onChange={set('authors')} />}
          {current.key === 'books' && <ReadBooksPicker value={state.readBooks} onChange={set('readBooks')} />}
          {current.key === 'extras' && <LengthAndGoals value={state} onChange={setState} />}

          {error && (
            <p role="alert" className="rounded-xl bg-blush px-4 py-3 text-sm font-semibold text-danger">
              {error}
            </p>
          )}

          <div className="flex items-center justify-between gap-3 pt-2">
            <Button variant="ghost" onClick={() => { setError(''); setStep(step - 1) }} disabled={step === 0 || saving}>
              <ArrowLeft className="size-4" aria-hidden="true" /> Back
            </Button>
            <div className="flex items-center gap-2">
              {(current.key === 'authors' || current.key === 'books') && (
                <span className="hidden text-sm text-secondary sm:inline">Optional</span>
              )}
              <Button onClick={next} loading={saving}>
                {step === STEPS.length - 1 ? (
                  <>
                    <Sparkles className="size-4" aria-hidden="true" /> Finish
                  </>
                ) : (
                  <>
                    Next <ArrowRight className="size-4" aria-hidden="true" />
                  </>
                )}
              </Button>
            </div>
          </div>
        </section>
      </main>
    </div>
  )
}
