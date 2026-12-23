import { useState } from 'react'
import { Link } from 'react-router-dom'
import { Award, BookOpen, BookmarkPlus, CheckCircle2, Compass, FileText, Lock, RefreshCw, Star } from 'lucide-react'
import { analyticsApi } from '../api/books'
import { useLoader } from '../lib/hooks'
import { LEVELS } from '../lib/constants'
import MascotSays from '../components/mascot/MascotSays'
import EmptyState from '../components/ui/EmptyState'
import CatLoader from '../components/ui/CatLoader'
import Button from '../components/ui/Button'
import ChartCard from '../components/stats/ChartCard'
import RankedBars from '../components/stats/RankedBars'
import ActivityChart, { monthLabel } from '../components/stats/ActivityChart'
import GoalMeter from '../components/stats/GoalMeter'

const WINDOWS = [6, 12, 24]

function StatTile({ icon: Icon, label, value, hint }) {
  return (
    <li className="paper flex flex-col gap-1 p-4">
      <span className="flex items-center gap-2 text-sm font-semibold text-secondary">
        <Icon className="size-4 text-secondary" aria-hidden="true" /> {label}
      </span>
      <span className="font-display text-3xl font-bold tabular-nums">{value}</span>
      {hint && <span className="text-xs text-secondary">{hint}</span>}
    </li>
  )
}

function WindowPicker({ value, onChange }) {
  return (
    <div role="radiogroup" aria-label="Time range" className="flex rounded-full border border-accent bg-white/70 p-0.5">
      {WINDOWS.map((w) => (
        <button key={w} type="button" role="radio" aria-checked={value === w} onClick={() => onChange(w)}
          className={`rounded-full px-3 py-1 text-sm font-semibold transition ${value === w ? 'bg-primary text-surface' : 'text-primary hover:bg-petal'}`}>
          {w} mo
        </button>
      ))}
    </div>
  )
}

function mascotLine(overview) {
  const achieved = overview.milestones.filter((m) => m.achieved)
  const latest = achieved[achieved.length - 1]
  if (overview.goal.pace === 'COMPLETE') return { expression: 'celebrating', text: `You reached your ${overview.goal.year} goal! I am doing a little dance on the counter.` }
  if (latest) return { expression: 'celebrating', text: `Milestone unlocked: ${latest.label.toLowerCase()}! Every one of these numbers is a story you lived.` }
  if (overview.shelves.currentlyReading > 0) return { expression: 'reading', text: 'Finish your first book and I will start keeping score.' }
  return { expression: 'curious', text: 'Your stats are waiting for their first chapter.' }
}

/** Reading analytics: every figure comes from the reader's own library entries via /api/analytics. */
export default function StatsPage() {
  const [months, setMonths] = useState(12)
  const overview = useLoader(() => analyticsApi.overview(), [])
  const taste = useLoader(() => analyticsApi.taste(), [])
  const activity = useLoader(() => analyticsApi.activity(months), [months])

  if (overview.loading && !overview.data) return <CatLoader message="Counting your books…" />
  if (overview.error) {
    return (
      <MascotSays expression="sad">
        <p className="font-semibold">I could not load your reading stats.</p>
        <Button variant="secondary" onClick={overview.reload} className="mt-2">
          <RefreshCw className="size-4" aria-hidden="true" /> Try again
        </Button>
      </MascotSays>
    )
  }

  const o = overview.data
  if (o.shelves.total === 0) {
    return (
      <div className="flex flex-col gap-6">
        <h1 className="text-3xl font-bold sm:text-4xl">Your reading story</h1>
        <EmptyState expression="curious" title="No chapters yet"
          action={<Link to="/discover" className="inline-flex items-center gap-2 rounded-full bg-primary px-5 py-2.5 font-bold text-surface"><Compass className="size-4" aria-hidden="true" /> Find a book</Link>}>
          Add books to your library and mark what you have read. Your charts will grow from there.
        </EmptyState>
      </div>
    )
  }

  const line = mascotLine(o)
  const t = taste.data
  const genreRows = t?.genres.map((g) => ({
    key: g.slug, label: g.name, value: g.count,
    hint: g.averageRating != null ? `your average rating ${g.averageRating.toFixed(1)}` : null,
  })) ?? []
  const authorRows = t?.authors.map((a) => ({ key: a.id, label: a.name, value: a.count })) ?? []
  const levelRows = t?.levels.map((l) => ({
    key: l.level, label: LEVELS[l.level]?.label ?? 'Not yet classified', value: l.count, muted: l.level === 'UNCLASSIFIED',
  })) ?? []
  const totalFinishedInWindow = activity.data?.months.reduce((s, m) => s + m.finished, 0) ?? 0

  return (
    <div className="flex flex-col gap-8">
      <section className="paper flex flex-col gap-4 p-6 sm:p-8 md:flex-row md:items-center md:justify-between">
        <div>
          <h1 className="text-3xl font-bold sm:text-4xl">Your reading story</h1>
          <p className="mt-2 text-secondary">Everything here is counted from your own shelves.</p>
        </div>
        <MascotSays expression={line.expression} size={100} doily>
          <p className="font-display italic">{line.text}</p>
        </MascotSays>
      </section>

      <ul className="grid grid-cols-2 gap-3 md:grid-cols-3 xl:grid-cols-5" aria-label="Headline numbers">
        <StatTile icon={CheckCircle2} label="Books read" value={o.shelves.read} />
        <StatTile icon={BookOpen} label="Reading now" value={o.shelves.currentlyReading} />
        <StatTile icon={BookmarkPlus} label="Want to read" value={o.shelves.wantToRead} />
        <StatTile icon={FileText} label="Pages read" value={o.pagesRead.toLocaleString()}
          hint={o.booksWithPages < o.shelves.read ? `${o.shelves.read - o.booksWithPages} book(s) with unknown length not counted` : null} />
        <StatTile icon={Star} label="Your average rating" value={o.averageRatingGiven != null ? o.averageRatingGiven.toFixed(1) : '—'}
          hint={o.ratedCount ? `from ${o.ratedCount} rated book${o.ratedCount === 1 ? '' : 's'}` : 'rate finished books to see this'} />
      </ul>

      <section aria-label="Reading goal" className="paper p-5 sm:p-6">
        <GoalMeter goal={o.goal} undatedRead={o.undatedRead} />
      </section>

      <ChartCard
        title="Reading activity"
        subtitle={activity.data
          ? `${totalFinishedInWindow} book${totalFinishedInWindow === 1 ? '' : 's'} finished in the last ${months} months` +
            (activity.data.undatedRead ? ` · ${activity.data.undatedRead} read without a finish date not shown` : '')
          : 'Books finished per month'}
        controls={<WindowPicker value={months} onChange={setMonths} />}
        table={activity.data && {
          columns: ['Month', 'Finished', 'Started', 'Pages'],
          rows: activity.data.months.map((m) => [monthLabel(m.month, true), m.finished, m.started, m.pages]),
        }}
      >
        {activity.error && <p className="text-secondary">Could not load activity. <button type="button" onClick={activity.reload} className="font-bold underline">Try again</button></p>}
        {activity.data && (totalFinishedInWindow === 0
          ? <p className="rounded-2xl bg-wash px-4 py-6 text-center text-secondary">No books finished in this period yet. Mark a book as read and it will appear here.</p>
          : <ActivityChart months={activity.data.months} />)}
        {activity.loading && !activity.data && <div className="h-64 animate-pulse rounded-2xl bg-petal/50" aria-hidden="true" />}
      </ChartCard>

      {t && t.basedOnBooks === 0 ? (
        <MascotSays expression="thinking" size={100}>
          <p>Once you mark books as read, I will show your favourite genres, authors and reading levels here.</p>
        </MascotSays>
      ) : (
        <div className="grid gap-6 lg:grid-cols-2">
          <ChartCard title="Favourite genres" subtitle={t ? `From the ${t.basedOnBooks} book${t.basedOnBooks === 1 ? '' : 's'} you have read. A book can count towards several genres.` : ''}
            table={t && { columns: ['Genre', 'Books', 'Your avg. rating'], rows: t.genres.map((g) => [g.name, g.count, g.averageRating?.toFixed(1)]) }}>
            {t ? <RankedBars rows={genreRows} /> : <div className="h-40 animate-pulse rounded-2xl bg-petal/50" aria-hidden="true" />}
          </ChartCard>
          <ChartCard title="Favourite authors" subtitle="Authors you have read most."
            table={t && { columns: ['Author', 'Books'], rows: t.authors.map((a) => [a.name, a.count]) }}>
            {t ? <RankedBars rows={authorRows} /> : <div className="h-40 animate-pulse rounded-2xl bg-petal/50" aria-hidden="true" />}
          </ChartCard>
          <ChartCard className="lg:col-span-2" title="Reading levels" subtitle="How challenging the books you have read are, from our reading-level classifier."
            table={t && { columns: ['Level', 'Books'], rows: levelRows.map((l) => [l.label, l.value]) }}>
            {t ? <RankedBars rows={levelRows} /> : <div className="h-28 animate-pulse rounded-2xl bg-petal/50" aria-hidden="true" />}
          </ChartCard>
        </div>
      )}

      <section aria-labelledby="milestones" className="flex flex-col gap-3">
        <h2 id="milestones" className="text-2xl font-bold">Milestones</h2>
        <ul className="grid grid-cols-2 gap-3 sm:grid-cols-4 lg:grid-cols-7">
          {o.milestones.map((m) => (
            <li key={m.code} className={`flex flex-col items-center gap-1 rounded-2xl p-4 text-center ${m.achieved ? 'bg-highlight' : 'stitched bg-white/40'}`}>
              {m.achieved
                ? <Award className="size-7 text-primary" aria-hidden="true" />
                : <Lock className="size-6 text-secondary" aria-hidden="true" />}
              <span className={`text-sm font-bold ${m.achieved ? 'text-primary' : 'text-secondary'}`}>{m.label}</span>
              <span className="text-xs text-secondary">{m.achieved ? 'Unlocked' : 'Not yet'}</span>
            </li>
          ))}
        </ul>
      </section>
    </div>
  )
}
