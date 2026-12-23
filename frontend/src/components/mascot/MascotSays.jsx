import CatMascot from './CatMascot'
import { LaceDoily } from '../ui/Lace'

/** Purrcival plus a speech bubble. Stacks vertically on small screens. `doily` sets a lace doily behind him. */
export default function MascotSays({ expression = 'curious', size = 120, children, className = '', doily = false }) {
  return (
    <div className={`flex flex-col items-center gap-4 sm:flex-row sm:items-center ${className}`}>
      <span className="relative isolate flex shrink-0 items-center justify-center">
        {doily && (
          <LaceDoily size={Math.round(size * 1.45)}
            className="absolute left-1/2 top-1/2 -z-10 -translate-x-1/2 -translate-y-1/2 text-accent opacity-60" />
        )}
        <CatMascot expression={expression} size={size} />
      </span>
      {children && (
        <div className="speech-bubble max-w-md px-5 py-4 text-primary sm:ml-3" aria-live="polite">
          {children}
        </div>
      )}
    </div>
  )
}
