import { useId, useState } from 'react'
import { BarChart3, Table2 } from 'lucide-react'

/**
 * A titled card holding one figure, with a "table view" toggle so every value is available as text
 * (needed for screen readers and for the low-contrast context grey).
 * `table` is { columns: string[], rows: (string|number)[][] }.
 */
export default function ChartCard({ title, subtitle, controls, table, children, className = '' }) {
  const [asTable, setAsTable] = useState(false)
  const headingId = useId()
  return (
    <section aria-labelledby={headingId} className={`paper flex flex-col gap-4 p-5 sm:p-6 ${className}`}>
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div className="min-w-0">
          <h2 id={headingId} className="text-xl font-bold">{title}</h2>
          {subtitle && <p className="text-sm text-secondary">{subtitle}</p>}
        </div>
        <div className="flex flex-wrap items-center gap-2">
          {controls}
          {table && (
            <button
              type="button"
              onClick={() => setAsTable((v) => !v)}
              aria-pressed={asTable}
              className="inline-flex items-center gap-1.5 rounded-full border border-accent bg-white/70 px-3 py-1 text-sm font-semibold text-primary transition hover:bg-petal"
            >
              {asTable ? <BarChart3 className="size-4" aria-hidden="true" /> : <Table2 className="size-4" aria-hidden="true" />}
              {asTable ? 'Show chart' : 'Show table'}
            </button>
          )}
        </div>
      </div>
      {asTable && table ? (
        <div className="overflow-x-auto">
          <table className="w-full text-left text-sm">
            <thead>
              <tr className="border-b border-accent">
                {table.columns.map((c, i) => (
                  <th key={c} scope="col" className={`py-2 pr-4 font-bold ${i > 0 ? 'text-right' : ''}`}>{c}</th>
                ))}
              </tr>
            </thead>
            <tbody>
              {table.rows.map((row) => (
                <tr key={row[0]} className="border-b border-wash">
                  {row.map((cell, i) => (
                    i === 0
                      ? <th key={i} scope="row" className="py-1.5 pr-4 font-semibold">{cell}</th>
                      : <td key={i} className="py-1.5 pr-4 text-right tabular-nums">{cell ?? '—'}</td>
                  ))}
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      ) : children}
    </section>
  )
}
