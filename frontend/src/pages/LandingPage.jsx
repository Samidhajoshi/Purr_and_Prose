import { Link } from 'react-router-dom'
import {
  ArrowRight, BookHeart, BookOpenText, ChartNoAxesColumn, Gauge, GraduationCap, Heart, Lock, MessageCircleHeart,
  Shuffle, Sparkles, Star, Target, Users,
} from 'lucide-react'
import CatMascot from '../components/mascot/CatMascot'
import FloatingStars from '../components/ui/FloatingStars'
import { LaceDoily, LaceSides, LaceTrim } from '../components/ui/Lace'
import Logo from '../components/layout/Logo'
import BookCover from '../components/books/BookCover'
import LevelBadge from '../components/books/LevelBadge'
import { LEVELS } from '../lib/constants'

/*
 * Public landing page. Every "screen" shown here is an illustration built from the app's own components and is
 * labelled "Example": nothing on this page pretends to be live data or a real reader's statistics.
 */

const GENRES = ['Fantasy', 'Romance', 'Mystery', 'Thriller', 'Science Fiction', 'Historical Fiction', 'Horror',
  'Self-help', 'Philosophy', 'Classics', 'Young Adult', 'Biography', 'Adventure']

const STEPS = [
  { icon: MessageCircleHeart, title: 'Tell Purrcival your taste', body: 'Pick your reading level, favourite genres and authors, and a few books you have already read. It takes about two minutes.' },
  { icon: BookOpenText, title: 'Shelve and rate as you read', body: 'Want to Read, Currently Reading, Read or Dropped. Every rating and every book you put down teaches him a little more.' },
  { icon: Sparkles, title: 'Get picks with reasons', body: 'Your shelf of recommendations updates as you go, and each book says exactly why it is there.' },
]

const PROMISES = [
  { icon: Shuffle, title: 'Never random', body: 'Picks are ranked by how closely a book matches what you read, rate and tell us, not shuffled or paid for.' },
  { icon: MessageCircleHeart, title: 'Reasons you can check', body: 'Every reason comes from a real signal: a book you loved, a genre you chose, your reading level.' },
  { icon: GraduationCap, title: 'Honest about uncertainty', body: 'If a book’s reading level is only a rough guess, it is marked “tentative”, never dressed up as certain.' },
  { icon: Lock, title: 'Your notes stay yours', body: 'Reviews, notes and ratings are private to your library card.' },
]

const EXAMPLE_BOOK = { title: 'A Wizard of Earthsea', authors: [{ name: 'Ursula K. Le Guin' }] }

function ExampleTag({ className = '' }) {
  return (
    <span className={`rounded-full bg-primary px-2 py-0.5 text-[11px] font-bold tracking-wide text-surface uppercase ${className}`}>
      Example
    </span>
  )
}

/** A recommendation card as it appears on the home page. */
function ExampleRecommendation({ className = '' }) {
  return (
    <div className={`paper relative flex w-[19rem] gap-3 p-3 ${className}`} role="img"
      aria-label="Example recommendation card: A Wizard of Earthsea by Ursula K. Le Guin, recommended because you enjoyed The Hobbit">
      <ExampleTag className="absolute -top-2.5 right-3" />
      <BookCover book={EXAMPLE_BOOK} size="sm" className="w-20 shrink-0" />
      <div className="flex min-w-0 flex-col gap-1.5" aria-hidden="true">
        <p className="font-display font-bold leading-snug text-primary">A Wizard of Earthsea</p>
        <p className="text-sm font-semibold text-secondary">Ursula K. Le Guin</p>
        <LevelBadge level={{ level: 'MEDIUM', source: 'AUTOMATIC', confidence: 0.82 }} />
        <p className="mt-auto flex items-start gap-1.5 text-sm font-semibold text-success">
          <Sparkles className="mt-0.5 size-4 shrink-0" />
          Recommended because you enjoyed The Hobbit.
        </p>
      </div>
    </div>
  )
}

/** The "Why you might like it" breakdown from a book page: four signals on one scale. */
function ExampleExplanation() {
  const rows = [
    { icon: Users, label: 'Your reading history', value: 0.86 },
    { icon: Sparkles, label: 'Similar to books you liked', value: 0.74 },
    { icon: Heart, label: 'Your preferences', value: 0.62 },
    { icon: GraduationCap, label: 'Your reading level', value: 1 },
  ]
  return (
    <div className="paper relative flex flex-col gap-4 p-5 sm:p-6" role="img"
      aria-label="Example explanation: four signals scored from 0 to 1, reading history 0.86, similarity 0.74, preferences 0.62, reading level 1.0, with the reasons listed below">
      <ExampleTag className="absolute -top-2.5 right-4" />
      <p className="font-display text-lg font-bold text-primary" aria-hidden="true">Why you might like it</p>
      <ul className="flex flex-col gap-2.5" aria-hidden="true">
        {rows.map(({ icon: Icon, label, value }) => (
          <li key={label} className="grid grid-cols-[1.25rem_9.5rem_1fr] items-center gap-2 text-sm sm:grid-cols-[1.25rem_11rem_1fr]">
            <Icon className="size-4 text-secondary" />
            <span className="font-semibold text-primary">{label}</span>
            <span className="flex items-center gap-2">
              <span className="h-2.5 flex-1 rounded-full bg-petal">
                <span className="block h-full rounded-full bg-viz" style={{ width: `${value * 100}%` }} />
              </span>
              <span className="w-8 text-right font-bold tabular-nums text-primary">{value.toFixed(2)}</span>
            </span>
          </li>
        ))}
      </ul>
      <ul className="flex flex-col gap-1.5 border-t border-wash pt-3 text-sm" aria-hidden="true">
        <li className="flex gap-2"><Sparkles className="mt-0.5 size-4 shrink-0 text-success" /> Recommended because you enjoyed The Hobbit.</li>
        <li className="flex gap-2"><Heart className="mt-0.5 size-4 shrink-0 text-success" /> Matches your favourite genre: Fantasy.</li>
        <li className="flex gap-2"><GraduationCap className="mt-0.5 size-4 shrink-0 text-success" /> A comfortable read at your Medium level.</li>
      </ul>
    </div>
  )
}

/** A slice of the Stats page: goal meter plus books finished per month. */
function ExampleStats() {
  const months = [['Jul', 1], ['Aug', 0], ['Sep', 2], ['Oct', 1], ['Nov', 2], ['Dec', 1]]
  return (
    <div className="paper relative flex flex-col gap-5 p-5 sm:p-6" role="img"
      aria-label="Example reading stats: 7 of 12 books towards a yearly goal, and books finished per month from July to December: 1, 0, 2, 1, 2, 1">
      <ExampleTag className="absolute -top-2.5 right-4" />
      <div className="flex items-center gap-4" aria-hidden="true">
        <CatMascot expression="happy" size={64} float={false} title="" />
        <div className="flex-1">
          <p className="flex items-center gap-1.5 font-display font-bold text-primary"><Target className="size-4 text-secondary" /> Yearly goal</p>
          <p><span className="font-display text-3xl font-bold text-primary">7</span><span className="text-secondary"> of 12 books</span></p>
          <div className="mt-1 h-2.5 rounded-full bg-petal"><div className="h-full w-[58%] rounded-full bg-viz" /></div>
        </div>
      </div>
      <div aria-hidden="true">
        <p className="mb-2 text-sm font-semibold text-secondary">Books finished per month</p>
        <div className="flex h-28 items-end gap-3 border-b border-wash px-1">
          {months.map(([m, n]) => (
            <div key={m} className="flex flex-1 flex-col items-center gap-1">
              {n > 0 && <span className="text-xs font-bold text-primary">{n}</span>}
              <div className="w-full max-w-6 rounded-t-[4px] bg-viz" style={{ height: `${n * 36}px` }} />
            </div>
          ))}
        </div>
        <div className="flex gap-3 px-1 pt-1">
          {months.map(([m]) => <span key={m} className="flex-1 text-center text-xs text-secondary">{m}</span>)}
        </div>
      </div>
    </div>
  )
}

/** Lace along the top and bottom of a tinted band, like the trim of a tablecloth. */
function BandLace() {
  return (
    <>
      <LaceTrim edge="bottom" depth={24} className="absolute inset-x-0 bottom-full text-accent opacity-60" />
      <LaceTrim edge="top" depth={24} className="absolute inset-x-0 top-full text-accent opacity-60" />
    </>
  )
}

function SectionIntro({ eyebrow, title, children, center = false }) {
  return (
    <div className={center ? 'mx-auto max-w-2xl text-center' : 'max-w-xl'}>
      <p className="font-script text-3xl leading-none text-secondary sm:text-4xl">{eyebrow}</p>
      <h2 className="mt-1 text-3xl leading-tight font-bold text-primary sm:text-4xl">{title}</h2>
      {children && <div className="mt-4 text-lg text-secondary">{children}</div>}
    </div>
  )
}

function PrimaryCta({ children = 'Get my library card', className = '' }) {
  return (
    <Link to="/register"
      className={`inline-flex items-center gap-2 rounded-full bg-primary px-6 py-3 text-lg font-bold text-surface shadow-[0_4px_0_var(--color-ink)] transition hover:-translate-y-0.5 hover:shadow-[0_6px_0_var(--color-ink)] ${className}`}>
      {children} <ArrowRight className="size-5" aria-hidden="true" />
    </Link>
  )
}

export default function LandingPage() {
  return (
    <div className="min-h-dvh">
      <FloatingStars />
      <LaceSides />
      <a href="#main" className="sr-only focus:not-sr-only focus:fixed focus:top-3 focus:left-3 focus:z-50 focus:rounded-full focus:bg-primary focus:px-4 focus:py-2 focus:text-surface">
        Skip to content
      </a>

      <header className="sticky top-0 z-30 border-b border-accent/30 bg-page/85 backdrop-blur">
        <div className="mx-auto flex max-w-6xl items-center justify-between gap-2 px-3 py-3 sm:gap-4 sm:px-6">
          <Logo />
          <nav aria-label="Page sections" className="hidden items-center gap-1 lg:flex">
            {[['#how', 'How it works'], ['#features', 'Features'], ['#levels', 'Reading levels'], ['#promises', 'Our promises']].map(([href, label]) => (
              <a key={href} href={href} className="rounded-full px-3 py-2 font-semibold text-primary hover:bg-blush/70">{label}</a>
            ))}
          </nav>
          <nav className="flex shrink-0 items-center gap-1 sm:gap-2" aria-label="Account">
            <Link to="/login" className="whitespace-nowrap rounded-full px-3 py-2 font-bold text-primary hover:bg-blush/70 sm:px-4">Log in</Link>
            <Link to="/register" className="whitespace-nowrap rounded-full bg-primary px-3 py-2 font-bold text-surface sm:px-4 shadow-[0_3px_0_var(--color-ink)] transition hover:-translate-y-0.5">
              Sign up
            </Link>
          </nav>
        </div>
        <LaceTrim edge="top" depth={16} className="absolute inset-x-0 top-full text-accent opacity-70" />
      </header>

      <main id="main" className="animate-page-in">
        {/* ------------------------------------------------------------------ hero */}
        <section className="mx-auto grid max-w-6xl items-center gap-12 px-4 py-12 sm:px-6 md:grid-cols-[1.15fr_1fr] md:py-20">
          <div>
            <p className="mb-4 inline-flex items-center gap-2 rounded-full bg-petal px-3 py-1 text-sm font-bold text-primary">
              <BookHeart className="size-4" aria-hidden="true" /> A tiny bookshop with a very well-read cat
            </p>
            <h1 className="text-4xl leading-[1.05] font-bold text-primary sm:text-5xl md:text-6xl">
              Find your next chapter,{' '}
              <span className="mt-1 block font-script text-5xl leading-[1.15] font-normal text-secondary sm:text-6xl md:text-7xl">
                one purr at a time.
              </span>
            </h1>
            <p className="mt-6 max-w-xl text-lg text-secondary">
              Purrcival, our cat librarian, learns from every book you finish, every rating you give and every book you put
              down, then suggests what to open next, and tells you why.
            </p>
            <div className="mt-8 flex flex-wrap items-center gap-3">
              <PrimaryCta />
              <Link to="/login" className="rounded-full border-2 border-accent px-6 py-3 text-lg font-bold text-primary hover:bg-petal">
                I already have one
              </Link>
            </div>
            <p className="mt-4 text-sm text-secondary">Over 1,000 books on the shelves · Picks that explain themselves</p>
          </div>

          <div className="relative mx-auto flex w-full max-w-md flex-col items-center pb-4 md:pb-20">
            <div className="absolute inset-8 -z-10 rounded-full bg-blush/80 blur-3xl" aria-hidden="true" />
            <div className="speech-bubble speech-bubble--down mb-5 px-5 py-1.5 font-script text-3xl text-primary">
              Psst, I saved you something.
            </div>
            <div className="relative isolate flex items-center justify-center">
              <LaceDoily size={330} className="absolute left-1/2 top-1/2 -z-10 -translate-x-1/2 -translate-y-1/2 text-accent opacity-70" />
              <CatMascot expression="reading" size={240} />
            </div>
            <ExampleRecommendation className="-mt-6 animate-float md:absolute md:-right-4 md:bottom-0 md:mt-0" />
          </div>
        </section>

        {/* ------------------------------------------------------------------ how it works */}
        <section id="how" aria-labelledby="how-title" className="relative scroll-mt-24 bg-surface/60 py-20">
          <BandLace />
          <div className="mx-auto max-w-6xl px-4 sm:px-6">
            <SectionIntro eyebrow="How it works" title={<span id="how-title">Three steps to a shelf that knows you</span>} center />
            <ol className="mt-12 grid gap-8 md:grid-cols-3 md:gap-6">
              {STEPS.map(({ icon: Icon, title, body }, i) => (
                <li key={title} className="paper relative p-6 pt-8">
                  <span className="absolute -top-4 left-6 flex size-9 items-center justify-center rounded-full bg-primary font-display text-lg font-bold text-surface" aria-hidden="true">
                    {i + 1}
                  </span>
                  <Icon className="mb-3 size-7 text-secondary" aria-hidden="true" />
                  <h3 className="text-xl font-bold text-primary">{title}</h3>
                  <p className="mt-2 text-secondary">{body}</p>
                </li>
              ))}
            </ol>
          </div>
        </section>

        {/* ------------------------------------------------------------------ features */}
        <div id="features" className="scroll-mt-24">
          <section aria-labelledby="why-title" className="mx-auto grid max-w-6xl items-center gap-12 px-4 py-20 sm:px-6 md:grid-cols-2">
            <SectionIntro eyebrow="Recommendations" title={<span id="why-title">Picks that explain themselves</span>}>
              <p>
                Four things are weighed for every book: how similar it is to books you loved, what readers with your
                history went on to enjoy, the genres and authors you chose, and whether it suits your reading level.
              </p>
              <p className="mt-3">You see the score for each one, and the reasons are written from what actually counted.</p>
            </SectionIntro>
            <ExampleExplanation />
          </section>

          <section id="levels" aria-labelledby="levels-title" className="relative scroll-mt-24 bg-surface/60 py-20">
            <BandLace />
            <div className="mx-auto grid max-w-6xl items-center gap-12 px-4 sm:px-6 md:grid-cols-2">
              <ul className="order-2 grid gap-4 md:order-1">
                {Object.entries(LEVELS).map(([key, meta], i) => (
                  <li key={key} className={`paper flex items-center gap-4 p-5 ${i === 1 ? 'md:ml-8' : i === 2 ? 'md:ml-16' : ''}`}>
                    <span className="flex gap-1" aria-hidden="true">
                      {[1, 2, 3].map((d) => <span key={d} className={`size-3 rounded-full ${d <= meta.dots ? 'bg-primary' : 'bg-primary/15'}`} />)}
                    </span>
                    <span>
                      <span className="block font-display text-lg font-bold text-primary">{meta.label}</span>
                      <span className="block text-secondary">{meta.blurb}</span>
                    </span>
                  </li>
                ))}
              </ul>
              <div className="order-1 md:order-2">
                <SectionIntro eyebrow="Reading levels" title={<span id="levels-title">A stretch, not a slog</span>}>
                  <p>
                    Every book is placed at Beginner, Medium or Advanced by reading its actual text: sentence length,
                    word difficulty and vocabulary. Purrcival shows how confident he is, and a librarian can always
                    correct him.
                  </p>
                  <p className="mt-3 flex items-center gap-2 text-base">
                    <Gauge className="size-5 shrink-0" aria-hidden="true" /> Choose your level once; change it whenever you grow.
                  </p>
                </SectionIntro>
              </div>
            </div>
          </section>

          <section aria-labelledby="stats-title" className="mx-auto grid max-w-6xl items-center gap-12 px-4 py-20 sm:px-6 md:grid-cols-2">
            <SectionIntro eyebrow="Your reading story" title={<span id="stats-title">Watch your reading life grow</span>}>
              <p>
                Set a yearly goal and see whether you are on pace. Find out which genres and authors you return to,
                how far you have stretched your reading level, and celebrate milestones along the way.
              </p>
              <p className="mt-3 flex items-center gap-2 text-base">
                <ChartNoAxesColumn className="size-5 shrink-0" aria-hidden="true" /> Every number is counted from your own shelves.
              </p>
            </SectionIntro>
            <ExampleStats />
          </section>
        </div>

        {/* ------------------------------------------------------------------ catalogue */}
        <section aria-labelledby="shelves-title" className="relative bg-surface/60 py-20">
          <BandLace />
          <div className="mx-auto max-w-6xl px-4 sm:px-6">
            <SectionIntro eyebrow="On the shelves" title={<span id="shelves-title">Something for every kind of reader</span>} center>
              <p>Over a thousand books, from timeless classics to recent favourites, with covers and details from Open Library.</p>
            </SectionIntro>
            <ul className="mx-auto mt-10 flex max-w-4xl flex-wrap justify-center gap-3" aria-label="Genres">
              {GENRES.map((g, i) => (
                <li key={g} className={`rounded-full px-4 py-2 font-semibold text-primary shadow-[var(--shadow-book)] ${['bg-petal', 'bg-blush', 'bg-highlight', 'bg-wash'][i % 4]}`}>
                  {g}
                </li>
              ))}
            </ul>
          </div>
        </section>

        {/* ------------------------------------------------------------------ promises */}
        <section id="promises" aria-labelledby="promises-title" className="mx-auto max-w-6xl scroll-mt-24 px-4 py-20 sm:px-6">
          <SectionIntro eyebrow="Purrcival’s promises" title={<span id="promises-title">A librarian you can trust</span>} center />
          <ul className="mt-12 grid gap-5 sm:grid-cols-2 lg:grid-cols-4">
            {PROMISES.map(({ icon: Icon, title, body }) => (
              <li key={title} className="paper p-6 transition hover:-translate-y-1 hover:shadow-[var(--shadow-lift)]">
                <span className="mb-4 inline-flex size-11 items-center justify-center rounded-2xl bg-petal">
                  <Icon className="size-5 text-primary" aria-hidden="true" />
                </span>
                <h3 className="text-lg font-bold text-primary">{title}</h3>
                <p className="mt-2 text-secondary">{body}</p>
              </li>
            ))}
          </ul>
        </section>

        {/* ------------------------------------------------------------------ final call to action */}
        <section aria-labelledby="cta-title" className="px-4 pb-20 sm:px-6">
          <div className="mx-auto flex max-w-5xl flex-col items-center gap-8 rounded-[2rem] bg-primary px-6 py-14 text-center shadow-[var(--shadow-lift)] md:flex-row md:px-14 md:text-left">
            <CatMascot expression="celebrating" size={150} className="shrink-0" />
            <div className="flex-1">
              <h2 id="cta-title" className="text-3xl leading-tight font-bold text-surface sm:text-4xl">Your next favourite book is waiting.</h2>
              <p className="mt-3 text-lg text-page">Grab a library card, pick a few genres, and let Purrcival do the rest.</p>
              <p className="mt-2 font-script text-3xl text-blush">Happy reading, Purrcival</p>
            </div>
            <Link to="/register"
              className="inline-flex shrink-0 items-center gap-2 rounded-full bg-surface px-6 py-3 text-lg font-bold text-primary shadow-[0_4px_0_var(--color-ink)] transition hover:-translate-y-0.5">
              Start reading <ArrowRight className="size-5" aria-hidden="true" />
            </Link>
          </div>
        </section>
      </main>

      <footer className="border-t border-accent/30 bg-surface/60">
        <div className="mx-auto flex max-w-6xl flex-col gap-4 px-4 py-8 text-sm text-secondary sm:px-6 md:flex-row md:items-center md:justify-between">
          <Logo />
          <p className="font-script text-3xl text-primary">Find your next chapter, one purr at a time.</p>
          <p className="flex items-center gap-1.5">
            <Star className="size-4" aria-hidden="true" />
            Book data from <a href="https://openlibrary.org" className="font-semibold underline decoration-accent underline-offset-2 hover:text-primary" target="_blank" rel="noreferrer">Open Library</a>
          </p>
        </div>
      </footer>
    </div>
  )
}
