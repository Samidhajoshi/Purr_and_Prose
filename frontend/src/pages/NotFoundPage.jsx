import { Link } from 'react-router-dom'
import MascotSays from '../components/mascot/MascotSays'

export default function NotFoundPage() {
  return (
    <div className="flex min-h-dvh flex-col items-center justify-center gap-6 px-4 text-center">
      <MascotSays expression="surprised" size={160}>
        <p className="font-display text-lg italic">
          I have checked every shelf, even the dusty top one. This page is not here.
        </p>
      </MascotSays>
      <Link to="/" className="rounded-full bg-primary px-6 py-3 font-bold text-surface shadow-[0_3px_0_var(--color-ink)]">
        Back to the bookshop
      </Link>
    </div>
  )
}
