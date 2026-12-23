import { useId } from 'react'

export default function Select({ label, value, onChange, options, className = '' }) {
  const id = useId()
  return (
    <div className={`flex flex-col gap-1 ${className}`}>
      <label htmlFor={id} className="text-xs font-bold tracking-wide text-secondary uppercase">
        {label}
      </label>
      <select
        id={id}
        value={value ?? ''}
        onChange={(e) => onChange(e.target.value || null)}
        className="rounded-xl border-2 border-secondary/15 bg-white/80 px-3 py-2 font-semibold text-primary focus:border-accent focus:ring-4 focus:ring-petal focus:outline-none"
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
