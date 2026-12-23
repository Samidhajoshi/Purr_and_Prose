import CatMascot from '../../components/mascot/CatMascot'
import FloatingStars from '../../components/ui/FloatingStars'
import { LaceSides } from '../../components/ui/Lace'
import Logo from '../../components/layout/Logo'

/** Two-column "storybook spread": mascot page on the left, form page on the right. */
export default function AuthShell({ expression, speech, title, subtitle, children }) {
  return (
    <div className="flex min-h-dvh flex-col">
      <FloatingStars />
      <LaceSides />
      <header className="mx-auto w-full max-w-5xl px-4 py-4 sm:px-6">
        <Logo />
      </header>
      <main className="mx-auto grid w-full max-w-5xl flex-1 animate-page-in items-center gap-8 px-4 pb-12 sm:px-6 md:grid-cols-2">
        <section className="hidden flex-col items-center gap-6 text-center md:flex" aria-hidden="true">
          <div className="speech-bubble px-6 py-4 font-display text-xl italic speech-bubble--down">
            {speech}
          </div>
          <CatMascot expression={expression} size={240} title="" />
        </section>
        <section className="paper mx-auto w-full max-w-md p-6 sm:p-8">
          <div className="mb-6 flex items-center gap-3 md:block">
            <CatMascot expression={expression} size={64} className="md:hidden" title="" />
            <div>
              <h1 className="text-3xl font-bold text-primary">{title}</h1>
              {subtitle && <p className="mt-1 text-secondary">{subtitle}</p>}
            </div>
          </div>
          {children}
        </section>
      </main>
    </div>
  )
}
