/**
 * Ranked horizontal bars in one hue: name, bar, count. Bars share one baseline, so lengths compare exactly.
 * Each row is plain text (screen readers read "Fantasy, 5"); `hint` adds a second figure on hover/focus
 * rather than printing two numbers at the bar's end.
 * Rows with `muted: true` (e.g. "Unclassified") are context, drawn in the grey.
 */
export default function RankedBars({ rows, unit = 'book', max: forcedMax }) {
  const max = forcedMax ?? Math.max(1, ...rows.map((r) => r.value))
  return (
    <ul className="flex flex-col gap-2.5">
      {rows.map((r) => {
        const pct = (r.value / max) * 100
        const text = `${r.label}: ${r.value} ${unit}${r.value === 1 ? '' : 's'}${r.hint ? `, ${r.hint}` : ''}`
        return (
          <li key={r.key ?? r.label} title={text} className="group grid grid-cols-[minmax(6rem,10rem)_1fr] items-center gap-3 sm:grid-cols-[12rem_1fr]">
            <span className="truncate text-sm font-semibold text-primary">{r.label}</span>
            <span className="relative mr-10 flex h-5 items-center" aria-label={text}>
              {r.value > 0 && (
                <span
                  className={`block h-3.5 rounded-r-[4px] transition-[width,opacity] duration-500 group-hover:opacity-80 ${r.muted ? 'bg-viz-muted' : 'bg-viz'}`}
                  style={{ width: `max(${pct}%, 4px)` }}
                />
              )}
              <span className="absolute text-sm font-bold tabular-nums text-primary" style={{ left: `calc(max(${pct}%, 4px) + 6px)` }}>
                {r.value}
              </span>
            </span>
          </li>
        )
      })}
    </ul>
  )
}
