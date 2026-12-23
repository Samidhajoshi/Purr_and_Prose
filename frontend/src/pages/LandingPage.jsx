import { Link } from 'react-router-dom'
import { BookOpenText, Sparkles, Gauge } from 'lucide-react'
import CatMascot from '../components/mascot/CatMascot'
import FloatingStars from '../components/ui/FloatingStars'
import Logo from '../components/layout/Logo'

const FEATURES = [
  {
    icon: Sparkles,
    title: 'Picks with reasons',
    body: 'Every suggestion tells you why: a book you loved, an author you follow, a genre you keep returning to.',
    tint: 'bg-lilac',
  },
  {
    icon: Gauge,
    title: 'Right-sized reads',
    body: 'Books are sorted into Beginner, Medium and Advanced, so your next step is a stretch, not a slog.',
    tint: 'bg-blush',
  },
  {
    icon: BookOpenText,
    title: 'A shelf of your own',
    body: 'Track what you want to read, what you are reading, and what you have finished, with private notes.',
    tint: 'bg-sage',
  },
]

export default function LandingPage() {
  return (
    <div className="min-h-dvh">
      <FloatingStars />
      <header className="mx-auto flex max-w-6xl items-center justify-between px-4 py-4 sm:px-6">
        <Logo />
        <nav className="flex items-center gap-2" aria-label="Account">
          <Link to="/login" className="rounded-full px-4 py-2 font-bold text-plum hover:bg-blush/70">
            Log in
          </Link>
          <Link
            to="/register"
            className="rounded-full bg-plum px-4 py-2 font-bold text-cream shadow-[0_3px_0_#2f2236] transition hover:-translate-y-0.5"
          >
            Sign up
          </Link>
        </nav>
      </header>

      <main className="mx-auto max-w-6xl animate-page-in px-4 sm:px-6">
        <section className="grid items-center gap-10 py-10 md:grid-cols-[1.2fr_1fr] md:py-16">
          <div>
            <p className="mb-3 inline-block rounded-full bg-lilac px-3 py-1 text-sm font-bold text-plum">
              A tiny bookshop with a very well-read cat
            </p>
            <h1 className="text-4xl leading-tight font-bold text-plum sm:text-5xl md:text-6xl">
              Find your next chapter, <em className="text-cocoa">one purr at a time.</em>
            </h1>
            <p className="mt-5 max-w-xl text-lg text-plum-soft">
              Tell Purrcival what you love to read. He learns from every book you finish, every five-star rating and every book you put down,
              and recommends what to open next.
            </p>
            <div className="mt-8 flex flex-wrap gap-3">
              <Link
                to="/register"
                className="rounded-full bg-plum px-6 py-3 text-lg font-bold text-cream shadow-[0_4px_0_#2f2236] transition hover:-translate-y-0.5"
              >
                Get my library card
              </Link>
              <Link to="/login" className="rounded-full border-2 border-lavender px-6 py-3 text-lg font-bold text-plum hover:bg-lilac">
                I already have one
              </Link>
            </div>
          </div>
          <div className="relative mx-auto">
            <div className="absolute inset-6 -z-10 rounded-full bg-lilac/80 blur-2xl" aria-hidden="true" />
            <CatMascot expression="reading" size={300} />
          </div>
        </section>

        <section aria-labelledby="features-heading" className="pb-20">
          <h2 id="features-heading" className="sr-only">
            What Purr &amp; Prose does
          </h2>
          <ul className="grid gap-5 md:grid-cols-3">
            {FEATURES.map(({ icon: Icon, title, body, tint }, i) => (
              <li
                key={title}
                className={`paper p-6 transition hover:-translate-y-1 hover:shadow-[var(--shadow-lift)] ${i === 1 ? 'md:translate-y-6' : ''}`}
              >
                <span className={`mb-4 inline-flex size-11 items-center justify-center rounded-2xl ${tint}`}>
                  <Icon className="size-5 text-plum" aria-hidden="true" />
                </span>
                <h3 className="text-xl font-bold">{title}</h3>
                <p className="mt-2 text-plum-soft">{body}</p>
              </li>
            ))}
          </ul>
        </section>
      </main>
    </div>
  )
}
