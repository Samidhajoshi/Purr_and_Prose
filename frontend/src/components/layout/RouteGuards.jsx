import { Navigate, Outlet, useLocation } from 'react-router-dom'
import { useAuth } from '../../context/AuthContext'
import CatLoader from '../ui/CatLoader'

/** Only for signed-in users; remembers where they were going. */
export function ProtectedRoute() {
  const { status } = useAuth()
  const location = useLocation()
  if (status === 'loading') return <CatLoader fullScreen message="Checking your library card…" />
  if (status !== 'authenticated') return <Navigate to="/login" replace state={{ from: location }} />
  return <Outlet />
}

/** Login/register pages: signed-in users skip straight to their dashboard. */
export function PublicOnlyRoute() {
  const { status } = useAuth()
  if (status === 'loading') return <CatLoader fullScreen message="Checking your library card…" />
  if (status === 'authenticated') return <Navigate to="/home" replace />
  return <Outlet />
}

/** Inside the app: readers who have not finished onboarding are guided there first. */
export function OnboardingGate() {
  const { user } = useAuth()
  if (!user.onboardingCompleted) return <Navigate to="/onboarding" replace />
  return <Outlet />
}

/** The onboarding wizard itself: once completed, readers go home (preferences stay editable at /preferences). */
export function OnboardingOnly() {
  const { user } = useAuth()
  if (user.onboardingCompleted) return <Navigate to="/home" replace />
  return <Outlet />
}
