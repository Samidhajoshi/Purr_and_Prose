import CatMascot from './CatMascot'

/** Purrcival plus a speech bubble. Stacks vertically on small screens. */
export default function MascotSays({ expression = 'curious', size = 120, children, className = '' }) {
  return (
    <div className={`flex flex-col items-center gap-4 sm:flex-row sm:items-center ${className}`}>
      <CatMascot expression={expression} size={size} className="shrink-0" />
      {children && (
        <div className="speech-bubble max-w-md px-5 py-4 text-plum sm:ml-3" aria-live="polite">
          {children}
        </div>
      )}
    </div>
  )
}
