import { Link } from 'react-router-dom'
import CatMascot from '../mascot/CatMascot'

export default function Logo({ to = '/' }) {
  return (
    <Link to={to} className="group flex items-center gap-2 rounded-full pr-2" aria-label="Purr & Prose home">
      <CatMascot expression="happy" size={40} float={false} title="" className="transition group-hover:rotate-[-6deg]" />
      <span className="font-display text-xl font-bold text-plum sm:text-2xl">
        Purr <span className="italic text-cocoa">&amp;</span> Prose
      </span>
    </Link>
  )
}
