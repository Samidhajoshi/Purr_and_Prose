import { useId } from 'react'

/*
 * Hand-drawn lace, built as SVG so it stays crisp at any size and follows the theme (it is drawn in
 * `currentColor`). Purely decorative: every element here is aria-hidden and ignores the pointer.
 *
 * The motif is one tile, drawn with its straight (selvedge) edge on the left and two scallops bulging to the
 * right. It is 120 x 200 units and repeats seamlessly, then is turned or mirrored for each use:
 *   - a beaded band along the straight edge
 *   - a diagonal mesh net filling the lace
 *   - double-outlined scallops with picot dots along the rim
 *   - a snowflake medallion in each scallop, a small rosette where scallops meet, and scrollwork curls
 */

const W = 120
const H = 200
const SCALLOP = 100

const f = (n) => Math.round(n * 100) / 100

function bezierPoint([p0, p1, p2, p3], t) {
  const u = 1 - t
  const a = u * u * u, b = 3 * u * u * t, c = 3 * u * t * t, d = t * t * t
  return [a * p0[0] + b * p1[0] + c * p2[0] + d * p3[0], a * p0[1] + b * p1[1] + c * p2[1] + d * p3[1]]
}

function bezierTangent([p0, p1, p2, p3], t) {
  const u = 1 - t
  return [
    3 * u * u * (p1[0] - p0[0]) + 6 * u * t * (p2[0] - p1[0]) + 3 * t * t * (p3[0] - p2[0]),
    3 * u * u * (p1[1] - p0[1]) + 6 * u * t * (p2[1] - p1[1]) + 3 * t * t * (p3[1] - p2[1]),
  ]
}

/** A scallop from (x0, y) to (x0, y + SCALLOP), bulging right to about x0 + reach. */
const scallop = (y, x0, reach, inset = 0) => [
  [x0, y + inset], [x0 + reach, y + 8 + inset], [x0 + reach, y + SCALLOP - 8 - inset], [x0, y + SCALLOP - inset],
]
const curve = ([, p1, p2, p3]) => `C${f(p1[0])},${f(p1[1])} ${f(p2[0])},${f(p2[1])} ${f(p3[0])},${f(p3[1])}`

function snowflake(cx, cy, r, branches = true) {
  const arms = []
  for (let i = 0; i < 6; i++) {
    const a = (Math.PI / 3) * i - Math.PI / 2
    const [dx, dy] = [Math.cos(a), Math.sin(a)]
    arms.push(`M${f(cx)},${f(cy)} L${f(cx + dx * r)},${f(cy + dy * r)}`)
    if (branches) {
      const bx = cx + dx * r * 0.58, by = cy + dy * r * 0.58
      for (const side of [-1, 1]) {
        const ba = a + side * 0.75
        arms.push(`M${f(bx)},${f(by)} L${f(bx + Math.cos(ba) * r * 0.38)},${f(by + Math.sin(ba) * r * 0.38)}`)
      }
    }
  }
  return arms.join(' ')
}

/** Builds the tile once at module load: plain path strings, no runtime cost per render. */
function buildTile() {
  const outer = [0, 1].map((i) => scallop(i * SCALLOP, 78, 38))
  const inner = [0, 1].map((i) => scallop(i * SCALLOP, 74, 30, 4))
  const filigree = [0, 1].map((i) => scallop(i * SCALLOP, 66, 26, 11))

  const shape = `M0,0 L78,0 ${outer.map(curve).join(' ')} L0,${H} Z`

  const mesh = []
  for (let k = -20; k <= 32; k++) {
    mesh.push(`M0,${k * 8} L${W},${k * 8 + W}`, `M0,${k * 8 + W} L${W},${k * 8}`)
  }

  const picots = []
  for (const c of outer) {
    for (let i = 1; i < 14; i++) {
      const t = i / 14
      const [x, y] = bezierPoint(c, t)
      const [dx, dy] = bezierTangent(c, t)
      const len = Math.hypot(dx, dy) || 1
      picots.push([f(x + (dy / len) * 2.6), f(y - (dx / len) * 2.6)])
    }
  }

  const beads = []
  for (let y = 3; y < H; y += 6.25) beads.push(f(y))

  const curls = []
  for (const y of [0, SCALLOP, H]) {
    for (const s of [-1, 1]) {
      curls.push(`M19,${y} C34,${y} 42,${y + s * 9} 39,${y + s * 17} C37,${y + s * 23} 29,${y + s * 22} 30,${y + s * 16} C31,${y + s * 12} 36,${y + s * 13} 35,${y + s * 16}`)
    }
  }

  return {
    shape,
    mesh: mesh.join(' '),
    outline: `M78,0 ${outer.map(curve).join(' ')}`,
    inner: inner.map((c) => `M${f(c[0][0])},${f(c[0][1])} ${curve(c)}`).join(' '),
    filigree: filigree.map((c) => `M${f(c[0][0])},${f(c[0][1])} ${curve(c)}`).join(' '),
    picots,
    beads,
    medallions: [50, 150].map((y) => snowflake(58, y, 15)).join(' '),
    rosettes: [0, 100, 200].map((y) => snowflake(46, y, 6, false)).join(' '),
    curls: curls.join(' '),
  }
}

const TILE = buildTile()

function TileArt({ clipId }) {
  return (
    <g fill="none" stroke="currentColor" strokeLinecap="round" strokeLinejoin="round">
      <defs>
        <clipPath id={clipId}><path d={TILE.shape} /></clipPath>
      </defs>
      <path d={TILE.shape} fill="currentColor" fillOpacity="0.07" stroke="none" />
      <path d={TILE.mesh} clipPath={`url(#${clipId})`} strokeWidth="0.7" strokeOpacity="0.45" />
      <path d={TILE.filigree} strokeWidth="1.1" strokeOpacity="0.8" />
      <path d={TILE.inner} strokeWidth="1.3" />
      <path d={TILE.outline} strokeWidth="2.4" />
      <path d={TILE.curls} strokeWidth="1.6" />
      <path d={TILE.medallions} strokeWidth="1.6" />
      <path d={TILE.rosettes} strokeWidth="1.3" />
      {[50, 150].map((y) => <circle key={y} cx="58" cy={y} r="2.6" fill="currentColor" stroke="none" />)}
      {TILE.picots.map(([x, y], i) => <circle key={i} cx={x} cy={y} r="1.7" fill="currentColor" stroke="none" />)}
      <line x1="3" y1="0" x2="3" y2={H} strokeWidth="1.4" />
      <line x1="15" y1="0" x2="15" y2={H} strokeWidth="1.4" />
      <line x1="19" y1="0" x2="19" y2={H} strokeWidth="0.8" strokeOpacity="0.7" />
      {TILE.beads.map((y) => <circle key={y} cx="9" cy={y} r="2.3" fill="currentColor" stroke="none" />)}
    </g>
  )
}

const safeId = (id) => id.replace(/[^a-zA-Z0-9_-]/g, '')

/**
 * A repeating strip of lace that fills its box.
 * edge: where the straight edge sits: 'left' | 'right' (vertical strips) or 'top' | 'bottom' (horizontal trims).
 * scale: tile size; the lace is 120 * scale px deep.
 */
export function LaceStrip({ edge = 'left', scale = 0.6, className = '' }) {
  const id = safeId(useId())
  const s = scale
  const vertical = edge === 'left' || edge === 'right'
  const transform = {
    left: `matrix(${s},0,0,${s},0,0)`,
    right: `matrix(${-s},0,0,${s},${W * s},0)`,
    top: `matrix(0,${s},${s},0,0,0)`,
    bottom: `matrix(0,${-s},${s},0,0,${W * s})`,
  }[edge]
  return (
    <svg aria-hidden="true" focusable="false" className={`pointer-events-none block ${className}`} width="100%" height="100%">
      <defs>
        <pattern id={`lace-${id}`} patternUnits="userSpaceOnUse"
          width={vertical ? W * s : H * s} height={vertical ? H * s : W * s}>
          <g transform={transform}><TileArt clipId={`lace-clip-${id}`} /></g>
        </pattern>
      </defs>
      <rect width="100%" height="100%" fill={`url(#lace-${id})`} />
    </svg>
  )
}

/** Lace running down both sides of the window, only where there is empty margin beside the content. */
export function LaceSides() {
  return (
    <div aria-hidden="true" className="pointer-events-none fixed inset-y-0 left-0 right-0 -z-10 hidden min-[1360px]:block">
      <div className="absolute inset-y-0 left-0 w-[84px] text-accent opacity-70"><LaceStrip edge="left" scale={0.7} /></div>
      <div className="absolute inset-y-0 right-0 w-[84px] text-accent opacity-70"><LaceStrip edge="right" scale={0.7} /></div>
    </div>
  )
}

/** A thin scalloped trim; place it in a relatively positioned parent. */
export function LaceTrim({ edge = 'top', depth = 22, className = '' }) {
  return (
    <div aria-hidden="true" className={`pointer-events-none w-full ${className}`} style={{ height: depth }}>
      <LaceStrip edge={edge} scale={depth / W} />
    </div>
  )
}

/* ------------------------------------------------------------------------------------------------ doily */

function buildDoily() {
  const R = 100, N = 24, step = (2 * Math.PI) / N
  const at = (r, a) => [f(Math.cos(a) * r), f(Math.sin(a) * r)]
  let rim = ''
  const picots = []
  for (let i = 0; i < N; i++) {
    const a0 = i * step, a1 = a0 + step
    const p0 = at(R - 8, a0), c1 = at(R + 9, a0 + step * 0.2), c2 = at(R + 9, a0 + step * 0.8), p3 = at(R - 8, a1)
    rim += `${i === 0 ? `M${p0[0]},${p0[1]}` : ''} C${c1[0]},${c1[1]} ${c2[0]},${c2[1]} ${p3[0]},${p3[1]} `
    for (const t of [0.2, 0.4, 0.6, 0.8]) {
      const [x, y] = bezierPoint([p0, c1, c2, p3], t)
      const len = Math.hypot(x, y)
      picots.push([f(x + (x / len) * 3), f(y + (y / len) * 3)])
    }
  }
  const mesh = []
  for (let k = -16; k <= 16; k++) {
    mesh.push(`M${k * 9 - 120},-120 L${k * 9 + 120},120`, `M${k * 9 - 120},120 L${k * 9 + 120},-120`)
  }
  const beads = []
  for (let i = 0; i < 48; i++) beads.push(at(44, (i / 48) * 2 * Math.PI))
  const medallions = []
  for (let i = 0; i < 8; i++) {
    const [x, y] = at(68, (i / 8) * 2 * Math.PI + Math.PI / 8)
    medallions.push(snowflake(x, y, 10))
  }
  return { rim: rim + 'Z', picots, mesh: mesh.join(' '), beads, medallions: medallions.join(' ') }
}

const DOILY = buildDoily()

/** A round lace doily (e.g. behind the mascot). Size in px. */
export function LaceDoily({ size = 320, className = '' }) {
  const id = safeId(useId())
  return (
    <svg aria-hidden="true" focusable="false" viewBox="-115 -115 230 230" width={size} height={size}
      className={`pointer-events-none ${className}`}>
      <defs>
        <clipPath id={`doily-${id}`}>
          <path d="M0,-90 A90,90 0 1,1 0,90 A90,90 0 1,1 0,-90 Z M0,-48 A48,48 0 1,0 0,48 A48,48 0 1,0 0,-48 Z" clipRule="evenodd" />
        </clipPath>
      </defs>
      <g fill="none" stroke="currentColor" strokeLinecap="round">
        <path d={DOILY.rim} fill="currentColor" fillOpacity="0.08" strokeWidth="2" />
        <circle r="86" strokeWidth="1" strokeOpacity="0.8" />
        <path d={DOILY.mesh} clipPath={`url(#doily-${id})`} strokeWidth="0.6" strokeOpacity="0.45" />
        <path d={DOILY.medallions} strokeWidth="1.3" />
        <circle r="48" strokeWidth="1.2" />
        <circle r="40" strokeWidth="1" strokeOpacity="0.8" />
        {DOILY.beads.map(([x, y], i) => <circle key={`b${i}`} cx={x} cy={y} r="1.6" fill="currentColor" stroke="none" />)}
        {DOILY.picots.map(([x, y], i) => <circle key={`p${i}`} cx={x} cy={y} r="1.5" fill="currentColor" stroke="none" />)}
      </g>
    </svg>
  )
}
