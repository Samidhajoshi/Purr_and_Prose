import { useState } from 'react'
import { Link, useLocation, useNavigate } from 'react-router-dom'
import { useAuth } from '../../context/AuthContext'
import { useToast } from '../../components/ui/ToastProvider'
import Button from '../../components/ui/Button'
import Field from '../../components/ui/Field'
import AuthShell from './AuthShell'

export default function LoginPage() {
  const { login } = useAuth()
  const toast = useToast()
  const navigate = useNavigate()
  const location = useLocation()
  const [form, setForm] = useState({ email: '', password: '' })
  const [errors, setErrors] = useState({})
  const [formError, setFormError] = useState('')
  const [submitting, setSubmitting] = useState(false)

  const update = (field) => (e) => setForm((f) => ({ ...f, [field]: e.target.value }))

  const handleSubmit = async (e) => {
    e.preventDefault()
    setErrors({})
    setFormError('')
    setSubmitting(true)
    try {
      const user = await login(form)
      toast.success(`Welcome back, ${user.displayName}!`)
      navigate(location.state?.from?.pathname ?? '/home', { replace: true })
    } catch (err) {
      setErrors(err.fieldErrors ?? {})
      setFormError(err.message)
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <AuthShell
      expression={formError ? 'sad' : 'curious'}
      speech={formError ? 'Hmm, that key did not fit the lock.' : 'Welcome back! Your bookmark is right where you left it.'}
      title="Welcome back"
      subtitle="Log in to see what Purrcival has picked for you."
    >
      <form onSubmit={handleSubmit} noValidate className="flex flex-col gap-4">
        {formError && (
          <p role="alert" className="rounded-xl bg-blush px-4 py-3 text-sm font-semibold text-rose-deep">
            {formError}
          </p>
        )}
        <Field
          label="Email"
          type="email"
          autoComplete="email"
          required
          value={form.email}
          onChange={update('email')}
          error={errors.email}
        />
        <Field
          label="Password"
          type="password"
          autoComplete="current-password"
          required
          value={form.password}
          onChange={update('password')}
          error={errors.password}
        />
        <Button type="submit" loading={submitting} className="mt-2 w-full">
          Log in
        </Button>
        <p className="text-center text-sm text-plum-soft">
          New to the bookshop?{' '}
          <Link to="/register" className="font-bold text-plum underline decoration-lavender decoration-2 underline-offset-4">
            Get a library card
          </Link>
        </p>
      </form>
    </AuthShell>
  )
}
