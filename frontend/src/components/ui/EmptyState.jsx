import CatMascot from '../mascot/CatMascot'

export default function EmptyState({ expression = 'sleepy', title, children, action }) {
  return (
    <div className="stitched flex flex-col items-center gap-3 bg-white/40 px-6 py-10 text-center">
      <CatMascot expression={expression} size={110} />
      <h3 className="text-xl font-bold">{title}</h3>
      {children && <div className="max-w-md text-plum-soft">{children}</div>}
      {action}
    </div>
  )
}
