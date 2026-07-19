import { useState } from 'react'
import { useMutation, useQuery } from '@tanstack/react-query'
import { ArrowLeft } from 'lucide-react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { branchesApi } from '../api/branches'
import { rootsApi } from '../api/roots'
import { useAuth } from '../auth/context'
import { Field } from '../components/ui/Field'
import { ErrorState, PageLoader } from '../components/ui/States'

export function CreateBranchPage() {
  const { rootTitle } = useParams()
  const auth = useAuth()
  const navigate = useNavigate()
  const [form, setForm] = useState({
    title: '',
    description: '',
    tags: '',
    photoOriginalUrl: '',
  })

  const rootQuery = useQuery({
    queryKey: ['root', rootTitle],
    queryFn: ({ signal }) => rootsApi.get(rootTitle, signal),
  })

  const mutation = useMutation({
    mutationFn: (data) => branchesApi.create(data, auth.token),
    onSuccess: (branch) => navigate(`/b/${branch.id}`),
  })

  const updateField = (event) => {
    setForm((current) => ({
      ...current,
      [event.target.name]: event.target.value,
    }))
  }

  const submit = (event) => {
    event.preventDefault()
    mutation.mutate({
      ...form,
      title: form.title.trim(),
      description: form.description.trim(),
      tags: form.tags.trim(),
      photoOriginalUrl: form.photoOriginalUrl.trim(),
      rootTitle,
    })
  }

  if (rootQuery.isPending) return <PageLoader label="Opening Root" />
  if (rootQuery.isError) return <ErrorState error={rootQuery.error} />

  return (
    <section className="editor-page">
      <Link className="back-link" to={`/r/${encodeURIComponent(rootTitle)}`}>
        <ArrowLeft size={16} aria-hidden="true" />
        r/{rootTitle}
      </Link>
      <header className="page-header">
        <div>
          <p className="eyebrow">New post in r/{rootTitle}</p>
          <h1>Create Branch</h1>
          <p>{rootQuery.data.description}</p>
        </div>
      </header>

      <form className="form-panel form-panel--editor" onSubmit={submit}>
        <Field
          id="branch-title"
          name="title"
          label="Title"
          hint="Titles cannot contain slashes, question marks, or hash signs."
          value={form.title}
          onChange={updateField}
          error={mutation.error?.fieldErrors?.title}
          maxLength={255}
          required
        />
        <Field
          id="branch-description"
          name="description"
          as="textarea"
          rows={9}
          label="Post body"
          hint={`${form.description.length}/10000`}
          value={form.description}
          onChange={updateField}
          error={mutation.error?.fieldErrors?.description}
          maxLength={10_000}
          required
        />
        <Field
          id="branch-tags"
          name="tags"
          label="Tags"
          hint="Comma-separated, for example: design, tools, accessibility"
          value={form.tags}
          onChange={updateField}
          error={mutation.error?.fieldErrors?.tags}
          maxLength={255}
        />
        <Field
          id="branch-photo"
          name="photoOriginalUrl"
          type="url"
          label="Image URL"
          hint="Optional. Use a direct image URL."
          value={form.photoOriginalUrl}
          onChange={updateField}
          error={mutation.error?.fieldErrors?.photoOriginalUrl}
          maxLength={2_000}
        />

        {mutation.isError && (
          <p className="form-alert" role="alert">
            {mutation.error.message}
          </p>
        )}

        <div className="form-actions">
          <Link className="button button--quiet" to={`/r/${encodeURIComponent(rootTitle)}`}>
            Cancel
          </Link>
          <button className="button button--primary" disabled={mutation.isPending}>
            {mutation.isPending ? 'Publishing…' : 'Publish Branch'}
          </button>
        </div>
      </form>
    </section>
  )
}
