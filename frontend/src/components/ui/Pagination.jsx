import { ChevronLeft, ChevronRight } from 'lucide-react'

export default function Pagination({ page, totalPages, onChange }) {
  if (totalPages <= 1) return null
  const btn =
    'inline-flex items-center gap-1 rounded-full px-4 py-2 font-bold text-primary transition hover:bg-petal disabled:opacity-40 disabled:hover:bg-transparent'
  return (
    <nav className="flex items-center justify-center gap-3" aria-label="Pagination">
      <button className={btn} disabled={page === 0} onClick={() => onChange(page - 1)}>
        <ChevronLeft className="size-4" aria-hidden="true" /> Previous
      </button>
      <span className="text-sm font-semibold text-secondary" aria-current="page">
        Page {page + 1} of {totalPages}
      </span>
      <button className={btn} disabled={page + 1 >= totalPages} onClick={() => onChange(page + 1)}>
        Next <ChevronRight className="size-4" aria-hidden="true" />
      </button>
    </nav>
  )
}
