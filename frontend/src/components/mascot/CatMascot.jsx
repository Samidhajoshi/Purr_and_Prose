/**
 * Purrcival, the Purr & Prose cat librarian.
 *
 * One hand-built SVG with swappable parts, so every appearance shares one illustration style.
 * Expressions: happy | curious | reading | sleepy | surprised | sad | thinking | celebrating
 */

const PLUM = '#3B0A18'
const FUR = '#D9A47A'
const FUR_DARK = '#B9825A'
const MUZZLE = '#FFF1E0'
const PINK = '#EB7B91'
const SAGE = '#C04468'

function Eyes({ expression }) {
  switch (expression) {
    case 'happy':
    case 'celebrating':
      return (
        <g stroke={PLUM} strokeWidth="3.2" fill="none" strokeLinecap="round">
          <path d="M73 92 Q80 84 87 92" />
          <path d="M113 92 Q120 84 127 92" />
        </g>
      )
    case 'sleepy':
      return (
        <g stroke={PLUM} strokeWidth="3" fill="none" strokeLinecap="round">
          <path d="M73 91 Q80 95 87 91" />
          <path d="M113 91 Q120 95 127 91" />
        </g>
      )
    case 'reading':
      // looking down at the book
      return (
        <g fill={PLUM}>
          <ellipse cx="80" cy="94" rx="4.2" ry="3.4" />
          <ellipse cx="120" cy="94" rx="4.2" ry="3.4" />
        </g>
      )
    case 'surprised':
      return (
        <g>
          <circle cx="80" cy="90" r="6.5" fill={PLUM} />
          <circle cx="120" cy="90" r="6.5" fill={PLUM} />
          <circle cx="82.5" cy="87.5" r="2" fill="#fff" />
          <circle cx="122.5" cy="87.5" r="2" fill="#fff" />
        </g>
      )
    case 'sad':
      return (
        <g>
          <g stroke={PLUM} strokeWidth="2.4" strokeLinecap="round">
            <path d="M72 80 L86 76" />
            <path d="M128 80 L114 76" />
          </g>
          <circle cx="80" cy="92" r="4.6" fill={PLUM} />
          <circle cx="120" cy="92" r="4.6" fill={PLUM} />
        </g>
      )
    case 'thinking':
      return (
        <g fill={PLUM}>
          <circle cx="83" cy="87" r="4.8" />
          <circle cx="123" cy="87" r="4.8" />
          <circle cx="84.5" cy="85.5" r="1.5" fill="#fff" />
          <circle cx="124.5" cy="85.5" r="1.5" fill="#fff" />
        </g>
      )
    default: // curious
      return (
        <g className="animate-blink" style={{ transformOrigin: '100px 90px', transformBox: 'view-box' }}>
          <circle cx="80" cy="90" r="5.2" fill={PLUM} />
          <circle cx="120" cy="90" r="5.2" fill={PLUM} />
          <circle cx="81.8" cy="88.2" r="1.7" fill="#fff" />
          <circle cx="121.8" cy="88.2" r="1.7" fill="#fff" />
        </g>
      )
  }
}

function Mouth({ expression }) {
  const common = { stroke: PLUM, strokeWidth: 2.4, fill: 'none', strokeLinecap: 'round' }
  switch (expression) {
    case 'surprised':
      return <ellipse cx="100" cy="117" rx="4" ry="5" fill={PLUM} />
    case 'sad':
      return <path d="M92 119 Q100 113 108 119" {...common} />
    case 'happy':
    case 'celebrating':
      return <path d="M91 112 Q95.5 120 100 112 Q104.5 120 109 112 Q100 126 91 112 Z" fill={PLUM} />
    case 'thinking':
      return <path d="M94 115 L106 114" {...common} />
    default:
      return <path d="M92 112 Q96 117 100 112 Q104 117 108 112" {...common} />
  }
}

function Paws({ expression }) {
  if (expression === 'celebrating') {
    return (
      <g fill={FUR} stroke={FUR_DARK} strokeWidth="1.5">
        <ellipse cx="50" cy="118" rx="11" ry="13" transform="rotate(-25 50 118)" />
        <ellipse cx="150" cy="118" rx="11" ry="13" transform="rotate(25 150 118)" />
      </g>
    )
  }
  if (expression === 'reading') return null // paws hold the book instead
  return (
    <g fill={FUR} stroke={FUR_DARK} strokeWidth="1.5">
      <ellipse cx="80" cy="186" rx="13" ry="8" />
      <ellipse cx="120" cy="186" rx="13" ry="8" />
    </g>
  )
}

function Book() {
  return (
    <g>
      <path d="M58 160 Q79 150 100 160 L100 192 Q79 182 58 192 Z" fill="#EB7B91" stroke={PLUM} strokeWidth="2" />
      <path d="M142 160 Q121 150 100 160 L100 192 Q121 182 142 192 Z" fill="#FCEBEC" stroke={PLUM} strokeWidth="2" />
      <g stroke={PLUM} strokeWidth="1.2" opacity="0.45">
        <path d="M66 166 Q80 161 93 166" />
        <path d="M66 173 Q80 168 93 173" />
        <path d="M107 166 Q120 161 134 166" />
        <path d="M107 173 Q120 168 134 173" />
      </g>
      <g fill={FUR} stroke={FUR_DARK} strokeWidth="1.5">
        <ellipse cx="60" cy="176" rx="8" ry="10" />
        <ellipse cx="140" cy="176" rx="8" ry="10" />
      </g>
    </g>
  )
}

function Sparkles() {
  return (
    <g fill="#F2C14E">
      {[
        [28, 60, 0],
        [172, 52, 0.6],
        [36, 140, 1.2],
        [168, 136, 1.8],
      ].map(([x, y, delay]) => (
        <path
          key={`${x}-${y}`}
          className="animate-twinkle"
          style={{ animationDelay: `${delay}s`, transformOrigin: `${x}px ${y}px`, transformBox: 'view-box' }}
          d={`M${x} ${y - 8} L${x + 2.5} ${y - 2.5} L${x + 8} ${y} L${x + 2.5} ${y + 2.5} L${x} ${y + 8} L${x - 2.5} ${y + 2.5} L${x - 8} ${y} L${x - 2.5} ${y - 2.5} Z`}
        />
      ))}
    </g>
  )
}

const LABELS = {
  happy: 'smiling happily',
  curious: 'looking at you curiously',
  reading: 'reading a book',
  sleepy: 'dozing off',
  surprised: 'looking surprised',
  sad: 'looking a little sad',
  thinking: 'deep in thought',
  celebrating: 'celebrating with sparkles',
}

export default function CatMascot({ expression = 'curious', size = 160, className = '', float = true, title }) {
  // title="" marks a purely decorative use (e.g. inside a labelled link): hide it from screen readers.
  const decorative = title === ''
  const label = title || `Purrcival the cat librarian, ${LABELS[expression] ?? 'smiling'}`
  return (
    <svg
      viewBox="0 0 200 200"
      width={size}
      height={size}
      role={decorative ? undefined : 'img'}
      aria-label={decorative ? undefined : label}
      aria-hidden={decorative || undefined}
      focusable="false"
      className={`${float ? 'animate-float' : ''} ${className}`}
    >
      {/* tail */}
      <path
        className="animate-tail"
        style={{ transformOrigin: '140px 175px', transformBox: 'view-box' }}
        d="M140 175 Q185 170 178 128 Q174 110 186 100"
        stroke={FUR_DARK}
        strokeWidth="11"
        fill="none"
        strokeLinecap="round"
      />
      {/* body */}
      <ellipse cx="100" cy="160" rx="50" ry="36" fill={FUR} />
      <ellipse cx="100" cy="166" rx="28" ry="24" fill={MUZZLE} />
      {/* scarf */}
      <path d="M66 132 Q100 148 134 132 L132 142 Q100 156 68 142 Z" fill={SAGE} />
      <path d="M116 142 L126 168 L114 166 L110 146 Z" fill={SAGE} stroke="#8E2A4A" strokeWidth="1" />
      {/* ears */}
      <path d="M52 70 L58 26 L90 52 Z" fill={FUR} />
      <path d="M148 70 L142 26 L110 52 Z" fill={FUR} />
      <path d="M59 62 L62 36 L80 52 Z" fill={PINK} />
      <path d="M141 62 L138 36 L120 52 Z" fill={PINK} />
      {/* head */}
      <ellipse cx="100" cy="92" rx="54" ry="46" fill={FUR} />
      {/* tabby stripes */}
      <g stroke={FUR_DARK} strokeWidth="3.2" strokeLinecap="round">
        <path d="M100 48 L100 60" />
        <path d="M88 50 L91 60" />
        <path d="M112 50 L109 60" />
      </g>
      <ellipse cx="100" cy="112" rx="24" ry="16" fill={MUZZLE} />
      {/* cheeks */}
      <circle cx="66" cy="106" r="7" fill={PINK} opacity="0.5" />
      <circle cx="134" cy="106" r="7" fill={PINK} opacity="0.5" />

      <Eyes expression={expression} />

      {/* round reading glasses */}
      <g stroke={PLUM} strokeWidth="2.6" fill="rgba(255,255,255,0.18)">
        <circle cx="80" cy="91" r="14" />
        <circle cx="120" cy="91" r="14" />
      </g>
      <path d="M94 89 Q100 85 106 89" stroke={PLUM} strokeWidth="2.6" fill="none" />

      {/* nose + mouth */}
      <path d="M95 104 L105 104 L100 109.5 Z" fill={PINK} stroke="#D2617B" strokeWidth="1" strokeLinejoin="round" />
      <Mouth expression={expression} />

      {/* whiskers */}
      <g stroke={PLUM} strokeWidth="1.3" opacity="0.55" strokeLinecap="round">
        <path d="M70 112 L44 108" />
        <path d="M70 117 L45 120" />
        <path d="M130 112 L156 108" />
        <path d="M130 117 L155 120" />
      </g>

      {expression === 'sleepy' && (
        <text x="150" y="50" fontFamily="Fraunces, serif" fontSize="20" fill={PLUM} opacity="0.7">z</text>
      )}
      {expression === 'thinking' && (
        <g fill="#FFF8F8" stroke={PLUM} strokeWidth="1.5">
          <circle cx="160" cy="58" r="4" />
          <circle cx="172" cy="42" r="7" />
        </g>
      )}

      <Paws expression={expression} />
      {expression === 'reading' && <Book />}
      {expression === 'celebrating' && <Sparkles />}
    </svg>
  )
}
