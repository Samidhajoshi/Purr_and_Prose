import { useId } from 'react'

/** Labelled input with an accessible hint/error wired through aria-describedby. */
export default function Field({ label, error, hint, className = '', ...inputProps }) {
  const id = useId()
  const describedBy = error ? `${id}-error` : hint ? `${id}-hint` : undefined
  return (
    <div className={`flex flex-col gap-1.5 ${className}`}>
      <label htmlFor={id} className="text-sm font-bold text-primary">
        {label}
      </label>
      <input
        id={id}
        aria-invalid={error ? true : undefined}
        aria-describedby={describedBy}
        className={`rounded-xl border-2 bg-white/80 px-4 py-2.5 text-primary placeholder:text-secondary/60
          transition focus:border-accent focus:bg-white focus:outline-none focus:ring-4 focus:ring-petal
          ${error ? 'border-danger/60' : 'border-secondary/15'}`}
        {...inputProps}
      />
      {error ? (
        <p id={`${id}-error`} className="text-sm font-semibold text-danger">
          {error}
        </p>
      ) : hint ? (
        <p id={`${id}-hint`} className="text-sm text-secondary">
          {hint}
        </p>
      ) : null}
    </div>
  )
}
