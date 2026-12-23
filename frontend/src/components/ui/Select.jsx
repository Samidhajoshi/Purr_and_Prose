import { useId } from 'react'

export default function Select({ label, value, onChange, options, className = '' }) {
  const id = useId()
  return (
    <div className={`flex flex-col gap-1 ${className}`}>
      <label htmlFor={id} className="text-xs font-bold tracking-wide text-plum-soft uppercase">
        {label}
      </label>
      <select
        id={id}
        value={value ?? ''}
        onChange={(e) => onChange(e.target.value || null)}
        className="rounded-xl border-2 border-cocoa/15 bg-white/80 px-3 py-2 font-semibold text-plum focus:border-lavender focus:ring-4 focus:ring-lilac focus:outline-none"
      >
        {options.map(([v, text]) => (
          <option key={v} value={v}>
            {text}
          </option>
        ))}
      </select>
    </div>
  )
}
