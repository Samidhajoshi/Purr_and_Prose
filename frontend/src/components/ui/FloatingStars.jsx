// Decorative, fixed positions (no randomness on re-render), hidden from assistive tech.
const STARS = [
  { top: '8%', left: '6%', size: 14, delay: 0 },
  { top: '18%', left: '88%', size: 10, delay: 0.8 },
  { top: '42%', left: '3%', size: 9, delay: 1.6 },
  { top: '64%', left: '94%', size: 13, delay: 0.4 },
  { top: '82%', left: '12%', size: 11, delay: 2.1 },
  { top: '30%', left: '52%', size: 7, delay: 1.2 },
]

export default function FloatingStars() {
  return (
    <div aria-hidden="true" className="pointer-events-none fixed inset-0 -z-10 overflow-hidden">
      {STARS.map((s, i) => (
        <svg
          key={i}
          viewBox="0 0 20 20"
          width={s.size}
          height={s.size}
          className="absolute animate-twinkle"
          style={{ top: s.top, left: s.left, animationDelay: `${s.delay}s` }}
        >
          <path d="M10 0 L12.5 7.5 L20 10 L12.5 12.5 L10 20 L7.5 12.5 L0 10 L7.5 7.5 Z" fill="#EB7B91" />
        </svg>
      ))}
    </div>
  )
}
