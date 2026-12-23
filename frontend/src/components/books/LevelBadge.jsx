import { LEVELS } from '../../lib/constants'

/**
 * Reading level pill. Shows "Not yet classified" honestly when there is no level, and marks
 * low-confidence automatic levels so they are not presented as certain.
 */
export default function LevelBadge({ level, detailed = false }) {
  if (!level?.level) {
    return (
      <span className="inline-flex items-center rounded-full border border-dashed border-secondary/30 px-2.5 py-0.5 text-xs font-bold text-secondary">
        Level not yet classified
      </span>
    )
  }
  const meta = LEVELS[level.level]
  const confidence = level.confidence != null ? Number(level.confidence) : null
  const tentative = level.source === 'AUTOMATIC' && confidence != null && confidence < 0.5
  return (
    <span
      className="inline-flex items-center gap-1.5 rounded-full bg-petal px-2.5 py-0.5 text-xs font-bold text-primary"
      title={detailed ? undefined : `${meta.label} reading level`}
    >
      <span aria-hidden="true" className="flex gap-0.5">
        {[1, 2, 3].map((d) => (
          <span key={d} className={`size-1.5 rounded-full ${d <= meta.dots ? 'bg-primary' : 'bg-primary/20'}`} />
        ))}
      </span>
      {meta.label}
      {tentative && <span className="font-semibold text-secondary">(tentative)</span>}
      {detailed && (
        <span className="font-semibold text-secondary">
          · {level.source === 'MANUAL' ? 'set by a librarian' : `estimated${confidence != null ? `, ${Math.round(confidence * 100)}% confident` : ''}`}
        </span>
      )}
    </span>
  )
}
