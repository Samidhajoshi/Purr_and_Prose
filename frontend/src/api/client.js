import axios from 'axios'

const TOKEN_KEY = 'purrprose.token'

// localStorage can throw (blocked storage, some private modes). Fall back to memory so the app still works;
// the session then simply lasts until the tab is closed.
let memoryToken = null
const safe = (fn, fallback) => {
  try {
    return fn()
  } catch {
    return fallback()
  }
}

export const tokenStore = {
  get: () => safe(() => localStorage.getItem(TOKEN_KEY), () => memoryToken),
  set: (token) => {
    memoryToken = token
    safe(() => localStorage.setItem(TOKEN_KEY, token), () => {})
  },
  clear: () => {
    memoryToken = null
    safe(() => localStorage.removeItem(TOKEN_KEY), () => {})
  },
}

/** Shared axios instance: attaches the JWT and unwraps the { success, data, error } envelope. */
const client = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL || '/api',
  timeout: 15000,
  headers: { 'Content-Type': 'application/json' },
})

client.interceptors.request.use((config) => {
  const token = tokenStore.get()
  if (token) config.headers.Authorization = `Bearer ${token}`
  return config
})

// Listeners (the AuthContext) are told when the server rejects the session.
const unauthorizedListeners = new Set()
export const onUnauthorized = (fn) => {
  unauthorizedListeners.add(fn)
  return () => unauthorizedListeners.delete(fn)
}

client.interceptors.response.use(
  (response) => response,
  (error) => {
    const status = error.response?.status
    const isAuthCall = error.config?.url?.startsWith('/auth/')
    if (status === 401 && !isAuthCall) {
      tokenStore.clear()
      unauthorizedListeners.forEach((fn) => fn())
    }
    return Promise.reject(toApiError(error))
  },
)

/** Normalised error: { status, code, message, fieldErrors: { field: message } } */
export class ApiError extends Error {
  constructor({ status, code, message, fieldErrors }) {
    super(message)
    this.status = status
    this.code = code
    this.fieldErrors = fieldErrors
  }
}

function toApiError(error) {
  if (!error.response) {
    return new ApiError({
      status: 0,
      code: 'NETWORK',
      message: 'We could not reach the bookshop. Is the server running?',
      fieldErrors: {},
    })
  }
  const body = error.response.data?.error ?? {}
  const fieldErrors = Object.fromEntries((body.fieldErrors ?? []).map((f) => [f.field, f.message]))
  return new ApiError({
    status: error.response.status,
    code: body.code ?? 'UNKNOWN',
    message: body.message ?? 'Something went wrong. Please try again.',
    fieldErrors,
  })
}

/** Unwrap the envelope so callers get the payload directly. */
export const unwrap = (promise) => promise.then((res) => res.data?.data)

export default client
