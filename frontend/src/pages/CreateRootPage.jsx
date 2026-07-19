import { useState } from 'react'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { ArrowLeft } from 'lucide-react'
import { Link, useNavigate } from 'react-router-dom'
import { rootsApi } from '../api/roots'
import { useAuth } from '../auth/context'
import { Field } from '../components/ui/Field'

export function CreateRootPage() {
  const auth = useAuth()
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const [form, setForm] = useState({ title: '', description: '' })

  const mutation = useMutation({
    mutationFn: (data) => rootsApi.create(data, auth.token),
    onSuccess: (root) => {
      queryClient.invalidateQueries({ queryKey: ['roots'] })
      navigate(`/r/${encodeURIComponent(root.title)}`)
    },
  })

  const submit = (event) => {
    event.preventDefault()
    mutation.mutate({
      title: form.title.trim(),
      description: form.description.trim(),
    })
  }

  return (
    <section className="editor-page">
      <Link className="back-link" to="/">
        <ArrowLeft size={16} aria-hidden="true" />
        Back to feed
      </Link>
      <header className="page-header">
        <div>
          <p className="eyebrow">New community</p>
          <h1>Create Root</h1>
          <p>A Root brings Branches together around one clear topic.</p>
        </div>
      </header>

      <form className="form-panel form-panel--editor" onSubmit={submit}>
        <Field
          id="root-title"
          label="Name"
          hint="Choose carefully. Names cannot contain slashes, question marks, or hash signs."
          value={form.title}
          onChange={(event) => setForm({ ...form, title: event.target.value })}
          error={mutation.error?.fieldErrors?.title}
          maxLength={255}
          required
        />
        <Field
          id="root-description"
          as="textarea"
          rows={7}
          label="Description"
          hint={`${form.description.length}/10000. Explain the community's topic and rules.`}
          value={form.description}
          onChange={(event) =>
            setForm({ ...form, description: event.target.value })
          }
          error={mutation.error?.fieldErrors?.description}
          maxLength={10_000}
          required
        />

        {mutation.isError && (
          <p className="form-alert" role="alert">
            {mutation.error.message}
          </p>
        )}

        <div className="form-actions">
          <Link className="button button--quiet" to="/">
            Cancel
          </Link>
          <button className="button button--primary" disabled={mutation.isPending}>
            {mutation.isPending ? 'Creating…' : 'Create Root'}
          </button>
        </div>
      </form>
    </section>
  )
}
