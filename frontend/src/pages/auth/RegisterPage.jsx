import { useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { useAuth } from '../../context/AuthContext'
import { useToast } from '../../components/ui/ToastProvider'
import Button from '../../components/ui/Button'
import Field from '../../components/ui/Field'
import AuthShell from './AuthShell'

// Mirrors the server rules so users get instant feedback; the server remains the authority.
function validate({ email, password, displayName }) {
  const errors = {}
  if (!displayName.trim()) errors.displayName = 'What should Purrcival call you?'
  if (!/^\S+@\S+\.\S+$/.test(email.trim())) errors.email = 'Please enter a valid email address.'
  if (password.length < 8 || password.length > 72) errors.password = 'Use 8–72 characters.'
  else if (!/[A-Za-z]/.test(password) || !/\d/.test(password))
    errors.password = 'Include at least one letter and one number.'
  return errors
}

export default function RegisterPage() {
  const { register } = useAuth()
  const toast = useToast()
  const navigate = useNavigate()
  const [form, setForm] = useState({ displayName: '', email: '', password: '' })
  const [errors, setErrors] = useState({})
  const [formError, setFormError] = useState('')
  const [submitting, setSubmitting] = useState(false)

  const update = (field) => (e) => setForm((f) => ({ ...f, [field]: e.target.value }))

  const handleSubmit = async (e) => {
    e.preventDefault()
    setFormError('')
    const clientErrors = validate(form)
    setErrors(clientErrors)
    if (Object.keys(clientErrors).length) return

    setSubmitting(true)
    try {
      const user = await register(form)
      toast.success(`Your library card is ready, ${user.displayName}!`)
      navigate('/home', { replace: true })
    } catch (err) {
      setErrors(err.fieldErrors ?? {})
      setFormError(err.message)
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <AuthShell
      expression="happy"
      speech="A new reader! Let me fetch a fresh library card."
      title="Join the bookshop"
      subtitle="It takes a minute. Then we will find your next favourite story."
    >
      <form onSubmit={handleSubmit} noValidate className="flex flex-col gap-4">
        {formError && (
          <p role="alert" className="rounded-xl bg-blush px-4 py-3 text-sm font-semibold text-rose-deep">
            {formError}
          </p>
        )}
        <Field
          label="Your name"
          autoComplete="nickname"
          required
          maxLength={80}
          value={form.displayName}
          onChange={update('displayName')}
          error={errors.displayName}
        />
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
          autoComplete="new-password"
          required
          maxLength={72}
          value={form.password}
          onChange={update('password')}
          error={errors.password}
          hint="At least 8 characters, with a letter and a number."
        />
        <Button type="submit" loading={submitting} className="mt-2 w-full">
          Create my account
        </Button>
        <p className="text-center text-sm text-plum-soft">
          Already have a card?{' '}
          <Link to="/login" className="font-bold text-plum underline decoration-lavender decoration-2 underline-offset-4">
            Log in
          </Link>
        </p>
      </form>
    </AuthShell>
  )
}
