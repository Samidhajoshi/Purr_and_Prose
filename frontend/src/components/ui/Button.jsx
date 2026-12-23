import { Loader2 } from 'lucide-react'

const VARIANTS = {
  primary:
    'bg-primary text-surface shadow-[0_3px_0_var(--color-ink)] hover:-translate-y-0.5 hover:shadow-[0_5px_0_var(--color-ink)] active:translate-y-0.5 active:shadow-[0_1px_0_var(--color-ink)]',
  secondary:
    'bg-petal text-primary border border-accent hover:bg-accent/70',
  ghost: 'text-primary hover:bg-blush/70',
}

export default function Button({
  variant = 'primary',
  loading = false,
  disabled,
  className = '',
  children,
  type = 'button',
  ...props
}) {
  return (
    <button
      type={type}
      disabled={disabled || loading}
      aria-busy={loading || undefined}
      className={`inline-flex items-center justify-center gap-2 rounded-full px-5 py-2.5 font-bold transition duration-150
        disabled:cursor-not-allowed disabled:opacity-60 disabled:hover:translate-y-0 ${VARIANTS[variant]} ${className}`}
      {...props}
    >
      {loading && <Loader2 className="size-4 animate-spin" aria-hidden="true" />}
      {children}
    </button>
  )
}
