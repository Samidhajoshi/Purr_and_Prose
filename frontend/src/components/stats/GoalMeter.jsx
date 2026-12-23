import { Link } from 'react-router-dom'
import { Target } from 'lucide-react'
import CatMascot from '../mascot/CatMascot'

/** How Purrcival reacts to each pace, and what he says. Text always states the numbers; colour never carries meaning alone. */
export const PACE = {
  COMPLETE: { expression: 'celebrating', label: 'Goal reached', say: (g) => `You did it! ${g.readThisYear} books this year. Shall we raise the bar?` },
  AHEAD: { expression: 'happy', label: 'Ahead of pace', say: () => 'You are ahead of pace. My whiskers are impressed.' },
  ON_TRACK: { expression: 'reading', label: 'On track', say: () => 'Right on track. One cosy chapter at a time.' },
  BEHIND: { expression: 'thinking', label: 'A little behind', say: (g) => `A little behind, about ${Math.max(1, Math.round(g.expectedByNow - g.readThisYear))} book(s). A short one might help!` },
}

/**
 * Yearly goal as a meter: the fill is books finished this year, the track is the goal, and a dashed reference
 * marker shows where a steady pace would be today. `undatedRead` books (no finish date) cannot count towards a year.
 */
export default function GoalMeter({ goal, undatedRead = 0, compact = false }) {
  if (!goal || goal.pace === 'NO_GOAL') {
    return (
      <div className="flex items-center gap-4">
        <CatMascot expression="curious" size={compact ? 70 : 90} />
        <div>
          <p className="font-display text-lg font-bold">No reading goal yet</p>
          <p className="text-secondary">
            {goal?.readThisYear ? `You have finished ${goal.readThisYear} book${goal.readThisYear === 1 ? '' : 's'} this year. ` : ''}
            <Link to="/preferences" className="font-bold text-primary underline">Set a yearly goal</Link> and I will cheer you on.
          </p>
        </div>
      </div>
    )
  }

  const pace = PACE[goal.pace]
  const pct = Math.min(100, (goal.readThisYear / goal.target) * 100)
  const expectedPct = Math.min(100, (goal.expectedByNow / goal.target) * 100)

  return (
    <div className="flex flex-col gap-4 sm:flex-row sm:items-center">
      <CatMascot expression={pace.expression} size={compact ? 80 : 100} className="shrink-0 self-center" />
      <div className="flex min-w-0 flex-1 flex-col gap-2">
        <div className="flex flex-wrap items-baseline justify-between gap-2">
          <p className="flex items-center gap-2 font-display text-lg font-bold">
            <Target className="size-5 text-secondary" aria-hidden="true" /> {goal.year} reading goal
          </p>
          <p className="text-sm font-bold text-primary">{pace.label}</p>
        </div>
        <p>
          <span className="font-display text-4xl font-bold">{goal.readThisYear}</span>
          <span className="text-lg text-secondary"> of {goal.target} books</span>
        </p>

        <div className="relative pt-1 pb-6">
          <div
            role="meter"
            aria-valuemin={0}
            aria-valuemax={goal.target}
            aria-valuenow={goal.readThisYear}
            aria-label={`${goal.readThisYear} of ${goal.target} books read in ${goal.year}; a steady pace would be ${goal.expectedByNow} by today`}
            className="h-3 overflow-hidden rounded-full bg-petal"
          >
            <div className="h-full rounded-full bg-viz transition-[width] duration-700" style={{ width: `${pct}%` }} />
          </div>
          {goal.pace !== 'COMPLETE' && (
            <div className="pointer-events-none absolute top-0 h-5" style={{ left: `${expectedPct}%` }} aria-hidden="true">
              <div className="h-5 border-l-[1.5px] border-dashed border-secondary" />
              <span className={`absolute top-5 whitespace-nowrap text-xs text-secondary ${expectedPct > 70 ? 'right-0' : '-translate-x-1/2'}`}>
                Steady pace: {goal.expectedByNow}
              </span>
            </div>
          )}
        </div>

        <p className="text-secondary">{pace.say(goal)}</p>
        {goal.note && <p className="text-sm italic text-secondary">“{goal.note}”</p>}
        {undatedRead > 0 && (
          <p className="text-xs text-secondary">
            {undatedRead} book{undatedRead === 1 ? '' : 's'} you marked as read without a finish date {undatedRead === 1 ? 'is' : 'are'} not counted
            towards a year. Add a date in My Library to include {undatedRead === 1 ? 'it' : 'them'}.
          </p>
        )}
      </div>
    </div>
  )
}
