import { useState } from 'react'
import { Trash2 } from 'lucide-react'
import { libraryApi } from '../../api/books'
import { STATUSES, STATUS_ORDER } from '../../lib/constants'
import { useToast } from '../ui/ToastProvider'
import Button from '../ui/Button'
import { StarInput } from '../books/StarRating'

const today = () => new Date().toLocaleDateString('en-CA') // yyyy-mm-dd in local time

const CHEERS = {
  WANT_TO_READ: 'Added to Want to Read. I have dusted off a spot for it.',
  CURRENTLY_READING: 'Enjoy! I will keep your bookmark safe.',
  READ: 'Another one finished! Purrcival is doing a little dance.',
  DROPPED: 'Not every book is for every reader. Onwards!',
}

/** The four shelf buttons. Adds the book, or moves it between shelves. */
export function ShelfButtons({ bookId, entry, onChange }) {
  const toast = useToast()
  const [busy, setBusy] = useState(null)

  const choose = async (status) => {
    if (entry?.status === status) return
    setBusy(status)
    try {
      const saved = entry
        ? await libraryApi.update(entry.id, { ...editable(entry), status, rating: status === 'READ' ? entry.rating : null })
        : await libraryApi.add({ bookId, status })
      onChange(saved)
      toast.success(CHEERS[status])
    } catch (err) {
      toast.error(err.message)
    } finally {
      setBusy(null)
    }
  }

  return (
    <div className="grid grid-cols-2 gap-2" role="group" aria-label="Put this book on a shelf">
      {STATUS_ORDER.map((s) => {
        const meta = STATUSES[s]
        const on = entry?.status === s
        return (
          <Button
            key={s}
            variant={on ? 'primary' : 'secondary'}
            loading={busy === s}
            disabled={busy != null}
            aria-pressed={on}
            onClick={() => choose(s)}
            className="!px-3 text-sm"
          >
            {busy !== s && <meta.icon className="size-4" aria-hidden="true" />}
            {s === 'WANT_TO_READ' ? 'Want to Read' : s === 'CURRENTLY_READING' ? 'Reading' : meta.label}
          </Button>
        )
      })}
    </div>
  )
}

function editable(e) {
  return {
    status: e.status,
    rating: e.rating ?? null,
    notes: e.notes ?? '',
    progressPercent: e.progressPercent ?? 0,
    startedAt: e.startedAt ?? null,
    finishedAt: e.finishedAt ?? null,
  }
}

/** Progress, rating, dates and private notes for an existing shelf entry. */
export function ShelfDetails({ entry, onSaved, onRemoved }) {
  const toast = useToast()
  const [form, setForm] = useState(() => editable(entry))
  const [saving, setSaving] = useState(false)
  const [removing, setRemoving] = useState(false)
  const set = (k) => (v) => setForm((f) => ({ ...f, [k]: v }))
  const dirty = JSON.stringify(form) !== JSON.stringify(editable(entry))

  const save = async (e) => {
    e.preventDefault()
    setSaving(true)
    try {
      const saved = await libraryApi.update(entry.id, { ...form, notes: form.notes || null })
      onSaved(saved)
      setForm(editable(saved))
      toast.success('Saved to your library card.')
    } catch (err) {
      toast.error(err.message)
    } finally {
      setSaving(false)
    }
  }

  const remove = async () => {
    if (!window.confirm('Remove this book from your library? Your notes and rating will be lost.')) return
    setRemoving(true)
    try {
      await libraryApi.remove(entry.id)
      onRemoved()
      toast.info('Removed from your library.')
    } catch (err) {
      toast.error(err.message)
      setRemoving(false)
    }
  }

  const s = entry.status
  return (
    <form onSubmit={save} className="flex flex-col gap-4">
      {(s === 'CURRENTLY_READING' || s === 'DROPPED') && (
        <label className="flex flex-col gap-1">
          <span className="text-sm font-bold">Progress: {form.progressPercent}%</span>
          <input
            type="range"
            min="0"
            max={s === 'CURRENTLY_READING' ? 99 : 100}
            step="1"
            value={form.progressPercent}
            onChange={(e) => set('progressPercent')(Number(e.target.value))}
            className="accent-primary"
          />
        </label>
      )}
      {s === 'READ' && <StarInput value={form.rating} onChange={set('rating')} />}
      {s !== 'WANT_TO_READ' && (
        <div className="grid grid-cols-[repeat(auto-fit,minmax(150px,1fr))] gap-3">
          <DateField label="Started" value={form.startedAt} onChange={set('startedAt')} />
          {(s === 'READ' || s === 'DROPPED') && (
            <DateField label={s === 'READ' ? 'Finished' : 'Stopped'} value={form.finishedAt} onChange={set('finishedAt')} min={form.startedAt} />
          )}
        </div>
      )}
      <label className="flex flex-col gap-1">
        <span className="text-sm font-bold">Private notes</span>
        <textarea
          rows={4}
          maxLength={5000}
          value={form.notes}
          onChange={(e) => set('notes')(e.target.value)}
          placeholder="Favourite quotes, thoughts, who recommended it…"
          className="rounded-xl border-2 border-secondary/15 bg-white/80 px-3 py-2 text-primary focus:border-accent focus:ring-4 focus:ring-petal focus:outline-none"
        />
        <span className="text-xs text-secondary">Only you can see these.</span>
      </label>
      <div className="flex flex-wrap items-center justify-between gap-2">
        <Button type="submit" loading={saving} disabled={!dirty}>
          Save changes
        </Button>
        <Button variant="ghost" onClick={remove} loading={removing} className="text-danger">
          <Trash2 className="size-4" aria-hidden="true" /> Remove from library
        </Button>
      </div>
    </form>
  )
}

function DateField({ label, value, onChange, min }) {
  return (
    <label className="flex flex-col gap-1">
      <span className="text-sm font-bold">{label}</span>
      <input
        type="date"
        value={value ?? ''}
        min={min ?? undefined}
        max={today()}
        onChange={(e) => onChange(e.target.value || null)}
        className="w-full rounded-xl border-2 border-secondary/15 bg-white/80 px-3 py-2 text-primary focus:border-accent focus:ring-4 focus:ring-petal focus:outline-none"
      />
    </label>
  )
}
