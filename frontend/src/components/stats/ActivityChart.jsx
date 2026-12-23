import { Bar, BarChart, CartesianGrid, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts'

const VIZ = '#C04468' // --color-viz (Raspberry Swirl)
const GRID = '#F3D9DC' // one step off the card surface
const TEXT_SECONDARY = '#8E2A4A' // --color-secondary

/** "2026-03" -> Date (local, first of the month). */
export const monthDate = (ym) => {
  const [y, m] = ym.split('-').map(Number)
  return new Date(y, m - 1, 1)
}

export const monthLabel = (ym, withYear = false) =>
  monthDate(ym).toLocaleDateString(undefined, withYear ? { month: 'short', year: 'numeric' } : { month: 'short' })

/** Short month on the axis; the year goes on a second line under the first and last months and each January. */
function MonthTick({ x, y, payload, index, lastIndex }) {
  const ym = payload.value
  const showYear = index === 0 || index === lastIndex || ym.endsWith('-01')
  return (
    <text x={x} y={y + 12} textAnchor="middle" fill={TEXT_SECONDARY} fontSize={12}>
      <tspan x={x}>{monthLabel(ym)}</tspan>
      {showYear && <tspan x={x} dy={14} fontWeight={600}>{ym.slice(0, 4)}</tspan>}
    </text>
  )
}

function ActivityTooltip({ active, payload }) {
  if (!active || !payload?.length) return null
  const m = payload[0].payload
  return (
    <div className="rounded-xl border border-accent bg-white px-3 py-2 text-sm text-primary shadow-[var(--shadow-book)]">
      <p className="font-bold">{monthDate(m.month).toLocaleDateString(undefined, { month: 'long', year: 'numeric' })}</p>
      <p>{m.finished} book{m.finished === 1 ? '' : 's'} finished</p>
      {m.pages > 0 && <p className="text-secondary">{m.pages.toLocaleString()} pages</p>}
      <p className="text-secondary">{m.started} started</p>
    </div>
  )
}

/**
 * Books finished per month: one series, so one hue and no legend. Columns are capped at 24px with 4px rounded
 * caps on a square baseline; the whole month band is the hover target.
 */
export default function ActivityChart({ months }) {
  return (
    <div className="h-64 w-full" role="img"
      aria-label={`Column chart of books finished per month: ${months.map((m) => `${monthLabel(m.month, true)} ${m.finished}`).join(', ')}`}>
      <ResponsiveContainer width="100%" height="100%">
        <BarChart data={months} margin={{ top: 12, right: 8, bottom: 0, left: -16 }}>
          <CartesianGrid vertical={false} stroke={GRID} strokeWidth={1} />
          <XAxis dataKey="month" tickLine={false} axisLine={{ stroke: GRID }} interval="preserveStartEnd"
            tick={<MonthTick lastIndex={months.length - 1} />} minTickGap={6} height={36} />
          <YAxis allowDecimals={false} tickLine={false} axisLine={false} width={40}
            tick={{ fill: TEXT_SECONDARY, fontSize: 12 }} />
          <Tooltip content={<ActivityTooltip />} cursor={{ fill: '#FCEBEC', opacity: 0.6 }} />
          <Bar dataKey="finished" fill={VIZ} maxBarSize={24} radius={[4, 4, 0, 0]} isAnimationActive />
        </BarChart>
      </ResponsiveContainer>
    </div>
  )
}
