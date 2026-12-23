import client, { unwrap } from './client'

export const authApi = {
  register: ({ email, password, displayName }) =>
    unwrap(client.post('/auth/register', { email, password, displayName })),
  login: ({ email, password }) => unwrap(client.post('/auth/login', { email, password })),
}

export const userApi = {
  me: () => unwrap(client.get('/users/me')),
  updateProfile: ({ displayName }) => unwrap(client.patch('/users/me', { displayName })),
  /** Resolves to a fresh session ({ token, user }); every older token is revoked by the server. */
  changePassword: ({ currentPassword, newPassword }) =>
    unwrap(client.put('/users/me/password', { currentPassword, newPassword })),
}
