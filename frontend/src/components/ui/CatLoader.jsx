import CatMascot from '../mascot/CatMascot'

/** Loading state: Purrcival reads while a little page keeps turning. */
export default function CatLoader({ message = 'Fetching your books…', fullScreen = false }) {
  return (
    <div
      className={`flex flex-col items-center justify-center gap-3 text-primary ${fullScreen ? 'min-h-dvh' : 'py-16'}`}
      role="status"
      aria-live="polite"
    >
      <div className="relative">
        <CatMascot expression="reading" size={130} title="Purrcival is reading while we load" />
        <span
          aria-hidden="true"
          className="page-turn absolute bottom-[14px] left-1/2 block h-[22px] w-[30px] rounded-r-sm border border-primary/40 bg-surface"
          style={{ perspective: '200px' }}
        />
      </div>
      <p className="font-display text-lg italic">{message}</p>
    </div>
  )
}
