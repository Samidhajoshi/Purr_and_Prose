import { createContext, useCallback, useContext, useMemo, useRef, useState } from 'react'
import { CheckCircle2, Info, TriangleAlert, X } from 'lucide-react'

const ToastContext = createContext(null)

const STYLES = {
  success: { icon: CheckCircle2, ring: 'border-highlight', iconClass: 'text-success' },
  error: { icon: TriangleAlert, ring: 'border-blush', iconClass: 'text-danger' },
  info: { icon: Info, ring: 'border-accent', iconClass: 'text-primary' },
}

export function ToastProvider({ children }) {
  const [toasts, setToasts] = useState([])
  const nextId = useRef(1)

  const dismiss = useCallback((id) => setToasts((t) => t.filter((x) => x.id !== id)), [])

  const show = useCallback(
    (message, type = 'info', { duration = 4000 } = {}) => {
      const id = nextId.current++
      setToasts((t) => [...t.slice(-3), { id, message, type }])
      if (duration) setTimeout(() => dismiss(id), duration)
      return id
    },
    [dismiss],
  )

  const api = useMemo(
    () => ({
      show,
      success: (m, o) => show(m, 'success', o),
      error: (m, o) => show(m, 'error', o),
      info: (m, o) => show(m, 'info', o),
      dismiss,
    }),
    [show, dismiss],
  )

  return (
    <ToastContext.Provider value={api}>
      {children}
      <div
        className="pointer-events-none fixed inset-x-0 bottom-4 z-50 flex flex-col items-center gap-2 px-4 sm:right-6 sm:left-auto sm:items-end"
        role="status"
        aria-live="polite"
      >
        {toasts.map(({ id, message, type }) => {
          const { icon: Icon, ring, iconClass } = STYLES[type] ?? STYLES.info
          return (
            <div
              key={id}
              className={`paper pointer-events-auto flex w-full max-w-sm animate-toast-in items-start gap-3 border-2 px-4 py-3 ${ring}`}
            >
              <Icon className={`mt-0.5 size-5 shrink-0 ${iconClass}`} aria-hidden="true" />
              <p className="flex-1 text-sm font-semibold text-primary">{message}</p>
              <button
                onClick={() => dismiss(id)}
                className="rounded-full p-1 text-secondary hover:bg-blush"
                aria-label="Dismiss notification"
              >
                <X className="size-4" />
              </button>
            </div>
          )
        })}
      </div>
    </ToastContext.Provider>
  )
}

export function useToast() {
  const ctx = useContext(ToastContext)
  if (!ctx) throw new Error('useToast must be used inside <ToastProvider>')
  return ctx
}
