import { useState } from 'react'
import { useAuth } from '../context/AuthContext'
import { userApi } from '../api/auth'
import { useToast } from '../components/ui/ToastProvider'
import Button from '../components/ui/Button'
import Field from '../components/ui/Field'
import CatMascot from '../components/mascot/CatMascot'

function ProfileForm() {
  const { user, setUser } = useAuth()
  const toast = useToast()
  const [displayName, setDisplayName] = useState(user.displayName)
  const [error, setError] = useState('')
  const [saving, setSaving] = useState(false)

  const submit = async (e) => {
    e.preventDefault()
    setError('')
    if (!displayName.trim()) return setError('Your name cannot be empty.')
    setSaving(true)
    try {
      setUser(await userApi.updateProfile({ displayName }))
      toast.success('Name updated. Purrcival has rewritten your library card.')
    } catch (err) {
      setError(err.fieldErrors?.displayName ?? err.message)
    } finally {
      setSaving(false)
    }
  }

  return (
    <form onSubmit={submit} noValidate className="paper flex flex-col gap-4 p-6">
      <h2 className="text-2xl font-bold">Your details</h2>
      <Field label="Email" value={user.email} disabled readOnly hint="Email cannot be changed yet." />
      <Field
        label="Display name"
        value={displayName}
        maxLength={80}
        onChange={(e) => setDisplayName(e.target.value)}
        error={error}
      />
      <Button type="submit" loading={saving} disabled={displayName.trim() === user.displayName} className="self-start">
        Save changes
      </Button>
    </form>
  )
}

function PasswordForm() {
  const toast = useToast()
  const { acceptSession } = useAuth()
  const empty = { currentPassword: '', newPassword: '', confirm: '' }
  const [form, setForm] = useState(empty)
  const [errors, setErrors] = useState({})
  const [saving, setSaving] = useState(false)

  const update = (f) => (e) => setForm((s) => ({ ...s, [f]: e.target.value }))

  const submit = async (e) => {
    e.preventDefault()
    const errs = {}
    if (form.newPassword !== form.confirm) errs.confirm = 'The new passwords do not match.'
    setErrors(errs)
    if (Object.keys(errs).length) return
    setSaving(true)
    try {
      // The server signs out every other session and hands this tab a fresh token.
      acceptSession(await userApi.changePassword(form))
      setForm(empty)
      toast.success('Password changed. Any other devices have been signed out.')
    } catch (err) {
      setErrors(
        err.code === 'WRONG_PASSWORD' ? { currentPassword: err.message } : { ...err.fieldErrors, form: err.message },
      )
    } finally {
      setSaving(false)
    }
  }

  return (
    <form onSubmit={submit} noValidate className="paper flex flex-col gap-4 p-6">
      <h2 className="text-2xl font-bold">Change password</h2>
      {errors.form && !errors.newPassword && (
        <p role="alert" className="text-sm font-semibold text-danger">
          {errors.form}
        </p>
      )}
      <Field
        label="Current password"
        type="password"
        autoComplete="current-password"
        value={form.currentPassword}
        onChange={update('currentPassword')}
        error={errors.currentPassword}
      />
      <Field
        label="New password"
        type="password"
        autoComplete="new-password"
        maxLength={72}
        value={form.newPassword}
        onChange={update('newPassword')}
        error={errors.newPassword}
        hint="At least 8 characters, with a letter and a number."
      />
      <Field
        label="Confirm new password"
        type="password"
        autoComplete="new-password"
        value={form.confirm}
        onChange={update('confirm')}
        error={errors.confirm}
      />
      <Button type="submit" loading={saving} disabled={!form.currentPassword || !form.newPassword} className="self-start">
        Update password
      </Button>
    </form>
  )
}

export default function ProfilePage() {
  const { user } = useAuth()
  const since = user.memberSince ? new Date(user.memberSince).toLocaleDateString(undefined, { month: 'long', year: 'numeric' }) : null
  return (
    <div className="flex flex-col gap-8">
      <header className="flex items-center gap-4">
        <CatMascot expression="thinking" size={90} />
        <div>
          <h1 className="text-3xl font-bold sm:text-4xl">Your library card</h1>
          {since && <p className="text-secondary">Reader since {since}</p>}
        </div>
      </header>
      <div className="grid gap-6 lg:grid-cols-2">
        <ProfileForm />
        <PasswordForm />
      </div>
    </div>
  )
}
