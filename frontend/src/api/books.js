import client, { unwrap } from './client'

/** Turn a filters object into query params, dropping empty values and repeating array keys (genre=a&genre=b). */
export function toParams(filters) {
  const params = new URLSearchParams()
  Object.entries(filters).forEach(([key, value]) => {
    if (value === undefined || value === null || value === '') return
    if (Array.isArray(value)) value.forEach((v) => params.append(key, v))
    else params.append(key, value)
  })
  return params
}

export const booksApi = {
  /** Uses /books/search when there is a query (relevance ranking), /books otherwise. */
  list: (filters, { signal } = {}) =>
    unwrap(client.get(filters.q ? '/books/search' : '/books', { params: toParams(filters), signal })),
  get: (id) => unwrap(client.get(`/books/${id}`)),
  genres: () => unwrap(client.get('/genres')),
  suggestAuthors: (q, { signal } = {}) => unwrap(client.get('/authors', { params: { q }, signal })),
}

export const libraryApi = {
  list: ({ status, page = 0, size = 20 } = {}) =>
    unwrap(client.get('/library', { params: toParams({ status, page, size }) })),
  add: (entry) => unwrap(client.post('/library', entry)),
  update: (id, entry) => unwrap(client.put(`/library/${id}`, entry)),
  remove: (id) => client.delete(`/library/${id}`),
}

export const preferencesApi = {
  get: () => unwrap(client.get('/preferences')),
  update: (prefs) => unwrap(client.put('/preferences', prefs)),
  completeOnboarding: (body) => unwrap(client.post('/onboarding', body)),
}

export const recommendationsApi = {
  /** includeRead: the user explicitly asked to see books they have already read. */
  feed: ({ limit = 12, includeRead = false } = {}) =>
    unwrap(client.get('/recommendations', { params: { limit, includeRead } })),
  similar: (bookId, limit = 6) => unwrap(client.get(`/recommendations/similar/${bookId}`, { params: { limit } })),
  explain: (bookId) => unwrap(client.get(`/recommendations/explain/${bookId}`)),
}

export const adminApi = {
  /** With a level: manual override. Without: run the automatic classifier. */
  classify: (bookId, level) => unwrap(client.post(`/admin/books/${bookId}/classify`, level ? { level } : {})),
  clearManual: (bookId) => unwrap(client.delete(`/admin/books/${bookId}/manual-level`)),
  history: (bookId) => unwrap(client.get(`/admin/books/${bookId}/level-history`)),
}
