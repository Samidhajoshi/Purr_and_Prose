import { useState } from 'react'
import { ShieldCheck } from 'lucide-react'
import { adminApi } from '../../api/books'
import { LEVELS } from '../../lib/constants'
import Button from '../ui/Button'
import { useToast } from '../ui/ToastProvider'

/**
 * Librarian tools for one book (admins only; the API enforces this too).
 * A manual level always overrides the automatic classifier until it is cleared.
 */
export default function LevelAdminPanel({ book, onLevelChange }) {
  const toast = useToast()
  const [busy, setBusy] = useState(null)
  const [chosen, setChosen] = useState(book.readingLevel?.level ?? 'MEDIUM')
  const [last, setLast] = useState(null)
  const isManual = book.readingLevel?.source === 'MANUAL'

  const run = async (kind, action) => {
    setBusy(kind)
    try {
      const result = await action()
      if (result.effective) {
        setLast(result)
        onLevelChange(result.effective)
        toast.success(result.method === 'MANUAL' ? 'Reading level set.'
          : result.applied ? 'Classifier ran and the level was updated.' : 'Classifier ran; the manual level was kept.')
      } else {
        setLast(null)
        onLevelChange(result)
        toast.success('Manual level removed.')
      }
    } catch (e) {
      toast.error(e.message)
    } finally {
      setBusy(null)
    }
  }

  return (
    <section aria-labelledby="librarian" className="flex flex-col gap-3 rounded-2xl border-2 border-dashed border-lavender p-4">
      <h2 id="librarian" className="flex items-center gap-2 text-lg font-bold">
        <ShieldCheck className="size-5" aria-hidden="true" /> Librarian tools
      </h2>
      <div className="flex flex-wrap items-end gap-2">
        <div className="flex flex-col gap-1">
          <label htmlFor={`admin-level-${book.id}`} className="text-sm font-bold">Reading level</label>
          <select id={`admin-level-${book.id}`} value={chosen} onChange={(e) => setChosen(e.target.value)}
            className="rounded-xl border-2 border-lavender bg-white px-3 py-2 font-semibold">
            {Object.entries(LEVELS).map(([key, l]) => <option key={key} value={key}>{l.label}</option>)}
          </select>
        </div>
        <Button onClick={() => run('manual', () => adminApi.classify(book.id, chosen))} loading={busy === 'manual'}>
          Set manually
        </Button>
      </div>
      <div className="flex flex-wrap gap-2">
        <Button variant="secondary" onClick={() => run('auto', () => adminApi.classify(book.id))} loading={busy === 'auto'}>
          Run classifier
        </Button>
        {isManual && (
          <Button variant="ghost" onClick={() => run('clear', () => adminApi.clearManual(book.id))} loading={busy === 'clear'}>
            Remove manual level
          </Button>
        )}
      </div>
      {last && last.method === 'AUTOMATIC' && (
        <div className="text-sm text-plum-soft">
          <p>
            Classifier: <strong className="text-plum">{LEVELS[last.level].label}</strong>, {Math.round(last.confidence * 100)}% confidence ·
            Flesch {last.fleschReadingEase} · {last.sampleWordCount.toLocaleString()} words from{' '}
            {last.textSource === 'FULL_TEXT_EXTRACT' ? 'the full text' : 'the description'} · {last.modelVersion}
          </p>
          {last.notes?.length > 0 && <ul className="mt-1 list-disc pl-5">{last.notes.map((n) => <li key={n}>{n}</li>)}</ul>}
        </div>
      )}
    </section>
  )
}
