import { useState } from 'react'
import { NavLink, Outlet, useLocation, useNavigate } from 'react-router-dom'
import { BarChart3, BookHeart, Compass, Library, LogOut, Menu, SlidersHorizontal, UserRound, X } from 'lucide-react'
import { useAuth } from '../../context/AuthContext'
import { useToast } from '../ui/ToastProvider'
import Logo from './Logo'
import FloatingStars from '../ui/FloatingStars'
import { LaceSides, LaceTrim } from '../ui/Lace'

// Nav grows phase by phase: only link to pages that actually exist.
const NAV = [
  { to: '/home', label: 'Home', icon: BookHeart },
  { to: '/discover', label: 'Discover', icon: Compass },
  { to: '/library', label: 'My Library', icon: Library },
  { to: '/stats', label: 'Stats', icon: BarChart3 },
  { to: '/preferences', label: 'Preferences', icon: SlidersHorizontal },
  { to: '/profile', label: 'Profile', icon: UserRound },
]

function NavItem({ to, label, icon: Icon, onClick }) {
  return (
    <NavLink
      to={to}
      onClick={onClick}
      className={({ isActive }) =>
        `flex items-center gap-2 rounded-full px-4 py-2 font-bold transition ${
          isActive ? 'bg-petal text-primary' : 'text-secondary hover:bg-blush/70 hover:text-primary'
        }`
      }
    >
      <Icon className="size-4" aria-hidden="true" />
      {label}
    </NavLink>
  )
}

export default function AppLayout() {
  const { logout } = useAuth()
  const toast = useToast()
  const navigate = useNavigate()
  const location = useLocation()
  const [open, setOpen] = useState(false)

  const handleLogout = () => {
    logout()
    toast.info('See you soon! I will keep your seat warm.')
    navigate('/login')
  }

  return (
    <div className="flex min-h-dvh flex-col">
      <FloatingStars />
      <LaceSides />
      <a
        href="#main"
        className="sr-only focus:not-sr-only focus:fixed focus:top-3 focus:left-3 focus:z-50 focus:rounded-full focus:bg-primary focus:px-4 focus:py-2 focus:text-surface"
      >
        Skip to content
      </a>

      <header className="sticky top-0 z-30 border-b border-secondary/10 bg-surface/85 backdrop-blur">
        <nav className="mx-auto flex max-w-6xl items-center justify-between gap-4 px-4 py-3 sm:px-6" aria-label="Main">
          <Logo to="/home" />
          <div className="hidden items-center gap-1 lg:flex">
            {NAV.map((item) => (
              <NavItem key={item.to} {...item} />
            ))}
            <button
              onClick={handleLogout}
              className="ml-2 flex items-center gap-2 rounded-full px-4 py-2 font-bold text-secondary transition hover:bg-blush/70 hover:text-primary"
            >
              <LogOut className="size-4" aria-hidden="true" /> Log out
            </button>
          </div>
          <button
            className="rounded-full p-2 text-primary hover:bg-blush lg:hidden"
            onClick={() => setOpen((o) => !o)}
            aria-expanded={open}
            aria-controls="mobile-nav"
            aria-label={open ? 'Close menu' : 'Open menu'}
          >
            {open ? <X /> : <Menu />}
          </button>
        </nav>
        {open && (
          <div id="mobile-nav" className="border-t border-secondary/10 px-4 pb-4 lg:hidden">
            <div className="flex flex-col gap-1 pt-2">
              {NAV.map((item) => (
                <NavItem key={item.to} {...item} onClick={() => setOpen(false)} />
              ))}
              <button
                onClick={handleLogout}
                className="flex items-center gap-2 rounded-full px-4 py-2 text-left font-bold text-secondary hover:bg-blush/70"
              >
                <LogOut className="size-4" aria-hidden="true" /> Log out
              </button>
            </div>
          </div>
        )}
        <LaceTrim edge="top" depth={16} className="absolute inset-x-0 top-full text-accent opacity-70" />
      </header>

      {/* key on pathname replays the page-in transition on navigation */}
      <main id="main" key={location.pathname} className="mx-auto w-full max-w-6xl flex-1 animate-page-in px-4 py-8 sm:px-6">
        <Outlet />
      </main>

      <footer className="py-6 text-center text-sm text-secondary">
        <p className="font-display italic">Find your next chapter, one purr at a time.</p>
      </footer>
    </div>
  )
}
