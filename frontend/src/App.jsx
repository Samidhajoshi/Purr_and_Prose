import { lazy, Suspense } from 'react'
import { Route, Routes } from 'react-router-dom'
import AppLayout from './components/layout/AppLayout'
import { OnboardingGate, OnboardingOnly, ProtectedRoute, PublicOnlyRoute } from './components/layout/RouteGuards'
import LandingPage from './pages/LandingPage'
import LoginPage from './pages/auth/LoginPage'
import RegisterPage from './pages/auth/RegisterPage'
import HomePage from './pages/HomePage'
import ProfilePage from './pages/ProfilePage'
import NotFoundPage from './pages/NotFoundPage'
import CataloguePage from './pages/CataloguePage'
import BookDetailPage from './pages/BookDetailPage'
import LibraryPage from './pages/LibraryPage'
import OnboardingPage from './pages/OnboardingPage'
import PreferencesPage from './pages/PreferencesPage'
import CatLoader from './components/ui/CatLoader'

// Charts (Recharts) are only needed on the stats page, so it is loaded on demand.
const StatsPage = lazy(() => import('./pages/StatsPage'))

export default function App() {
  return (
    <Routes>
      <Route element={<PublicOnlyRoute />}>
        <Route path="/" element={<LandingPage />} />
        <Route path="/login" element={<LoginPage />} />
        <Route path="/register" element={<RegisterPage />} />
      </Route>

      <Route element={<ProtectedRoute />}>
        <Route element={<OnboardingOnly />}>
          <Route path="/onboarding" element={<OnboardingPage />} />
        </Route>
        <Route element={<OnboardingGate />}>
          <Route element={<AppLayout />}>
            <Route path="/home" element={<HomePage />} />
            <Route path="/discover" element={<CataloguePage />} />
            <Route path="/books/:id" element={<BookDetailPage />} />
            <Route path="/library" element={<LibraryPage />} />
            <Route path="/stats" element={<Suspense fallback={<CatLoader message="Counting your books…" />}><StatsPage /></Suspense>} />
            <Route path="/preferences" element={<PreferencesPage />} />
            <Route path="/profile" element={<ProfilePage />} />
          </Route>
        </Route>
      </Route>

      <Route path="*" element={<NotFoundPage />} />
    </Routes>
  )
}
