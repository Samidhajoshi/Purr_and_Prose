import { useState } from 'react'

// A soft, deterministic colour for each book, so the same book always looks the same while its cover loads.
const SPINES = ['#F3A2A9', '#F7C9CE', '#FCEBEC', '#EB7B91', '#F9E0E3', '#F0B3C0']

function hash(text) {
  let h = 0
  for (let i = 0; i < text.length; i++) h = (h * 31 + text.charCodeAt(i)) | 0
  return Math.abs(h)
}

/**
 * Cover image over an illustrated "cloth cover" (title + author). The illustration shows while the image loads
 * (Open Library's cover CDN can take seconds) and stays if the image is missing or fails.
 */
export default function BookCover({ book, className = '', size = 'md' }) {
  const [state, setState] = useState('loading') // loading | loaded | failed
  const src = book.coverUrl && size === 'sm' ? book.coverUrl.replace('-L.jpg', '-M.jpg') : book.coverUrl

  return (
    <div className={`relative aspect-[2/3] overflow-hidden rounded-l-sm rounded-r-lg shadow-[var(--shadow-book)] ${className}`}>
      <div
        className="absolute inset-0 flex flex-col justify-between p-3"
        style={{ background: SPINES[hash(book.title) % SPINES.length] }}
        aria-hidden={state === 'loaded' || undefined}
      >
        <span className={`font-display leading-tight font-bold text-primary ${size === 'sm' ? 'text-xs line-clamp-4' : 'text-lg line-clamp-5'}`}>
          {book.title}
        </span>
        <span className="text-xs text-secondary line-clamp-2">{book.authors?.[0]?.name}</span>
        {state === 'loading' && src && <span className="absolute inset-0 animate-pulse bg-white/20" />}
      </div>
      {src && state !== 'failed' && (
        <img
          src={src}
          alt={`Cover of ${book.title}`}
          loading="lazy"
          decoding="async"
          onLoad={() => setState('loaded')}
          onError={() => setState('failed')}
          className={`absolute inset-0 h-full w-full object-cover transition-opacity duration-500 ${state === 'loaded' ? 'opacity-100' : 'opacity-0'}`}
        />
      )}
      {/* spine shading */}
      <span aria-hidden="true" className="pointer-events-none absolute inset-y-0 left-0 w-2 bg-gradient-to-r from-black/15 to-transparent" />
    </div>
  )
}
