import { useState } from 'react'
import { CheckCircle2 } from 'lucide-react'
import { Link } from 'react-router-dom'
import { authApi } from '../api/auth'
import { Field } from '../components/ui/Field'

const initialForm = {
  username: '',
  email: '',
  password: '',
}

export function RegisterPage() {
  const [form, setForm] = useState(initialForm)
  const [fieldErrors, setFieldErrors] = useState({})
  const [error, setError] = useState('')
  const [registered, setRegistered] = useState(null)
  const [submitting, setSubmitting] = useState(false)

  const updateField = (event) => {
    const { name, value } = event.target
    setForm((current) => ({
      ...current,
      [name]: value,
    }))
    setFieldErrors((current) => ({ ...current, [name]: undefined }))
  }

  const submit = async (event) => {
    event.preventDefault()
    setError('')
    setFieldErrors({})
    setSubmitting(true)

    try {
      const response = await authApi.register(form)
      setRegistered(response)
    } catch (requestError) {
      setError(requestError.message)
      setFieldErrors(requestError.fieldErrors || {})
    } finally {
      setSubmitting(false)
    }
  }

  if (registered) {
    return (
      <section className="success-page">
        <CheckCircle2 aria-hidden="true" />
        <p className="eyebrow">Account created</p>
        <h1>Check your inbox, {registered.username}</h1>
        <p>
          We sent a verification link to <strong>{registered.email}</strong>. Once
          verified, you will be able to publish.
        </p>
        <Link className="button button--primary" to="/login">
          Go to sign in
        </Link>
      </section>
    )
  }

  return (
    <section className="auth-page">
      <div className="auth-intro">
        <p className="eyebrow">New member</p>
        <h1>Create your account</h1>
        <p>
          Your username will appear next to your posts and comments.
        </p>
      </div>

      <form className="form-panel" onSubmit={submit}>
        <Field
          id="register-username"
          name="username"
          label="Username"
          hint="3-33 letters, numbers, underscores, or hyphens"
          value={form.username}
          onChange={updateField}
          error={fieldErrors.username}
          minLength={3}
          maxLength={33}
          pattern="[A-Za-z0-9_-]{3,33}"
          autoComplete="username"
          autoCapitalize="none"
          spellCheck={false}
          required
        />
        <Field
          id="register-email"
          name="email"
          type="email"
          label="Email"
          value={form.email}
          onChange={updateField}
          error={fieldErrors.email}
          autoComplete="email"
          required
        />
        <Field
          id="register-password"
          name="password"
          type="password"
          label="Password"
          hint="8 to 72 characters"
          value={form.password}
          onChange={updateField}
          error={fieldErrors.password}
          minLength={8}
          maxLength={72}
          autoComplete="new-password"
          required
        />

        {error && (
          <p className="form-alert" role="alert">
            {error}
          </p>
        )}

        <button className="button button--primary button--wide" disabled={submitting}>
          {submitting ? 'Creating account…' : 'Sign up'}
        </button>
        <p className="form-switch">
          Already have an account? <Link to="/login">Sign in</Link>
        </p>
      </form>
    </section>
  )
}
