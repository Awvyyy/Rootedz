import { useState } from 'react'
import { Link, useLocation, useNavigate } from 'react-router-dom'
import { ArrowRight } from 'lucide-react'
import { useAuth } from '../auth/context'
import { Field } from '../components/ui/Field'

export function LoginPage() {
  const auth = useAuth()
  const navigate = useNavigate()
  const location = useLocation()
  const [form, setForm] = useState({ username: '', password: '' })
  const [error, setError] = useState('')
  const [submitting, setSubmitting] = useState(false)

  const updateField = (event) => {
    setForm((current) => ({
      ...current,
      [event.target.name]: event.target.value,
    }))
  }

  const submit = async (event) => {
    event.preventDefault()
    setError('')
    setSubmitting(true)

    try {
      await auth.login(form)
      const destination = location.state?.from?.pathname || '/'
      navigate(destination, { replace: true })
    } catch (requestError) {
      setError(requestError.message)
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <section className="auth-page">
      <div className="auth-intro">
        <p className="eyebrow">Get back to the conversation</p>
        <h1>Sign in to Rootedz</h1>
        <p>
          Once signed in, you can create communities, publish Branches, and reply with
          Leaves.
        </p>
      </div>

      <form className="form-panel" onSubmit={submit}>
        <Field
          id="login-username"
          name="username"
          autoComplete="username"
          autoCapitalize="none"
          spellCheck={false}
          label="Username"
          value={form.username}
          onChange={updateField}
          required
        />
        <Field
          id="login-password"
          name="password"
          type="password"
          autoComplete="current-password"
          label="Password"
          hint="8 to 72 characters"
          value={form.password}
          onChange={updateField}
          minLength={8}
          maxLength={72}
          required
        />

        {error && (
          <p className="form-alert" role="alert">
            {error}
          </p>
        )}

        <button className="button button--primary button--wide" disabled={submitting}>
          {submitting ? 'Signing in…' : 'Sign in'}
          {!submitting && <ArrowRight size={17} aria-hidden="true" />}
        </button>

        <p className="form-switch">
          Don&apos;t have an account yet? <Link to="/register">Sign up</Link>
        </p>
      </form>
    </section>
  )
}
