import { Link } from 'react-router-dom'
import CatMascot from '../mascot/CatMascot'

export default function Logo({ to = '/' }) {
  return (
    <Link to={to} className="group flex items-center gap-2 rounded-full pr-2" aria-label="Purr & Prose home">
      <CatMascot expression="happy" size={40} float={false} title="" className="transition group-hover:rotate-[-6deg]" />
      <span className="whitespace-nowrap font-display text-lg font-bold text-primary min-[400px]:text-xl sm:text-2xl">
        Purr <span className="italic text-secondary">&amp;</span> Prose
      </span>
    </Link>
  )
}
