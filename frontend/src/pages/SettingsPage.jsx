import { useState } from 'react'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { ShieldAlert } from 'lucide-react'
import { useNavigate } from 'react-router-dom'
import { usersApi } from '../api/users'
import { useAuth } from '../auth/context'
import { ConfirmDialog } from '../components/ui/ConfirmDialog'
import { Field } from '../components/ui/Field'

function MutationNotice({ mutation, successText }) {
  if (mutation.isError) {
    return (
      <p className="form-alert" role="alert">
        {mutation.error.message}
      </p>
    )
  }
  if (mutation.isSuccess) {
    return (
      <p className="form-success" role="status">
        {successText}
      </p>
    )
  }
  return null
}

export function SettingsPage() {
  const auth = useAuth()
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const [profile, setProfile] = useState(() => ({
    username: auth.user?.username || '',
    countryCode: auth.user?.countryCode || '',
    profilePictureUrl: auth.user?.profilePictureUrl || '',
  }))
  const [emailForm, setEmailForm] = useState(() => ({
    newEmail: auth.user?.email || '',
    password: '',
  }))
  const [passwordForm, setPasswordForm] = useState({
    oldPassword: '',
    newPassword: '',
  })
  const [deletePassword, setDeletePassword] = useState('')
  const [confirmDelete, setConfirmDelete] = useState(false)

  const refreshProfiles = async (previousUsername) => {
    await auth.refreshUser()
    queryClient.invalidateQueries({ queryKey: ['user', previousUsername] })
  }

  const usernameMutation = useMutation({
    mutationFn: () => usersApi.changeUsername(profile.username.trim(), auth.token),
    onSuccess: () => refreshProfiles(auth.user.username),
  })
  const countryMutation = useMutation({
    mutationFn: () =>
      usersApi.changeCountry(profile.countryCode.trim().toUpperCase(), auth.token),
    onSuccess: () => refreshProfiles(auth.user.username),
  })
  const pictureMutation = useMutation({
    mutationFn: () =>
      usersApi.changeProfilePicture(profile.profilePictureUrl.trim(), auth.token),
    onSuccess: () => refreshProfiles(auth.user.username),
  })
  const emailMutation = useMutation({
    mutationFn: () =>
      usersApi.changeEmail(emailForm.newEmail.trim(), emailForm.password, auth.token),
    onSuccess: () => {
      setEmailForm((current) => ({ ...current, password: '' }))
      auth.refreshUser()
    },
  })
  const resendVerificationMutation = useMutation({
    mutationFn: () => usersApi.resendVerification(auth.token),
  })
  const passwordMutation = useMutation({
    mutationFn: () =>
      usersApi.changePassword(
        passwordForm.oldPassword,
        passwordForm.newPassword,
        auth.token,
      ),
    onSuccess: () => setPasswordForm({ oldPassword: '', newPassword: '' }),
  })
  const deleteMutation = useMutation({
    mutationFn: () => usersApi.remove(deletePassword, auth.token),
    onSuccess: () => {
      setConfirmDelete(false)
      auth.logout()
      navigate('/')
    },
  })

  return (
    <section className="settings-page">
      <header className="page-header">
        <div>
          <p className="eyebrow">Account</p>
          <h1>Settings</h1>
          <p>Profile, contact details, and security.</p>
        </div>
      </header>

      <section className="settings-section">
        <div className="settings-section__intro">
          <h2>Public profile</h2>
          <p>Other members see this information next to your posts.</p>
        </div>
        <div className="settings-forms">
          <form
            className="settings-form"
            onSubmit={(event) => {
              event.preventDefault()
              usernameMutation.mutate()
            }}
          >
            <Field
              id="settings-username"
              label="Username"
              hint="3-33 letters, numbers, underscores, or hyphens"
              value={profile.username}
              onChange={(event) =>
                setProfile({ ...profile, username: event.target.value })
              }
              error={usernameMutation.error?.fieldErrors?.newUsername}
              minLength={3}
              maxLength={33}
              pattern="[A-Za-z0-9_-]{3,33}"
              autoCapitalize="none"
              spellCheck={false}
              required
            />
            <MutationNotice mutation={usernameMutation} successText="Username updated" />
            <button className="button button--quiet" disabled={usernameMutation.isPending}>
              Save username
            </button>
          </form>

          <form
            className="settings-form"
            onSubmit={(event) => {
              event.preventDefault()
              countryMutation.mutate()
            }}
          >
            <Field
              id="settings-country"
              label="Country code"
              hint="ISO 3166-1 two-letter code"
              value={profile.countryCode}
              onChange={(event) =>
                setProfile({
                  ...profile,
                  countryCode: event.target.value.toUpperCase(),
                })
              }
              error={countryMutation.error?.fieldErrors?.newCountryCode}
              minLength={2}
              maxLength={2}
              pattern="[A-Z]{2}"
              required
            />
            <MutationNotice mutation={countryMutation} successText="Country updated" />
            <button className="button button--quiet" disabled={countryMutation.isPending}>
              Save country
            </button>
          </form>

          <form
            className="settings-form"
            onSubmit={(event) => {
              event.preventDefault()
              pictureMutation.mutate()
            }}
          >
            <Field
              id="settings-picture"
              type="url"
              label="Profile image URL"
              hint="Paste a direct URL to add or replace your image."
              value={profile.profilePictureUrl}
              onChange={(event) =>
                setProfile({ ...profile, profilePictureUrl: event.target.value })
              }
              error={pictureMutation.error?.fieldErrors?.profilePictureUrl}
              maxLength={2_000}
              required
            />
            <MutationNotice mutation={pictureMutation} successText="Image updated" />
            <button className="button button--quiet" disabled={pictureMutation.isPending}>
              Save image
            </button>
          </form>
        </div>
      </section>

      <section className="settings-section">
        <div className="settings-section__intro">
          <h2>Email and password</h2>
          <p>After changing your email, you will need to verify it again.</p>
        </div>
        <div className="settings-forms">
          {!auth.user?.emailVerified && (
            <div className="settings-form">
              <h3>Verify your email</h3>
              <p>Send a fresh verification link to {auth.user?.email}.</p>
              <MutationNotice
                mutation={resendVerificationMutation}
                successText="Verification email sent"
              />
              <button
                className="button button--quiet"
                type="button"
                disabled={resendVerificationMutation.isPending}
                onClick={() => resendVerificationMutation.mutate()}
              >
                {resendVerificationMutation.isPending
                  ? 'Sending…'
                  : 'Resend verification email'}
              </button>
            </div>
          )}
          <form
            className="settings-form"
            onSubmit={(event) => {
              event.preventDefault()
              emailMutation.mutate()
            }}
          >
            <Field
              id="settings-email"
              type="email"
              label="New email"
              value={emailForm.newEmail}
              onChange={(event) =>
                setEmailForm({ ...emailForm, newEmail: event.target.value })
              }
              error={emailMutation.error?.fieldErrors?.newEmail}
              required
            />
            <Field
              id="settings-email-password"
              type="password"
              label="Current password"
              value={emailForm.password}
              onChange={(event) =>
                setEmailForm({ ...emailForm, password: event.target.value })
              }
              error={emailMutation.error?.fieldErrors?.password}
              minLength={8}
              maxLength={72}
              required
            />
            <MutationNotice mutation={emailMutation} successText="Email changed" />
            <button className="button button--quiet" disabled={emailMutation.isPending}>
              Change email
            </button>
          </form>

          <form
            className="settings-form"
            onSubmit={(event) => {
              event.preventDefault()
              passwordMutation.mutate()
            }}
          >
            <Field
              id="settings-old-password"
              type="password"
              label="Current password"
              value={passwordForm.oldPassword}
              onChange={(event) =>
                setPasswordForm({ ...passwordForm, oldPassword: event.target.value })
              }
              error={passwordMutation.error?.fieldErrors?.oldPassword}
              minLength={8}
              maxLength={72}
              required
            />
            <Field
              id="settings-new-password"
              type="password"
              label="New password"
              value={passwordForm.newPassword}
              onChange={(event) =>
                setPasswordForm({ ...passwordForm, newPassword: event.target.value })
              }
              error={passwordMutation.error?.fieldErrors?.newPassword}
              minLength={8}
              maxLength={72}
              required
            />
            <MutationNotice mutation={passwordMutation} successText="Password changed" />
            <button className="button button--quiet" disabled={passwordMutation.isPending}>
              Change password
            </button>
          </form>
        </div>
      </section>

      <section className="settings-section settings-section--danger">
        <div className="settings-section__intro">
          <ShieldAlert aria-hidden="true" />
          <h2>Delete account</h2>
          <p>This cannot be undone. Accounts with existing discussions may not be deleted.</p>
        </div>
        <form
          className="settings-form"
          onSubmit={(event) => {
            event.preventDefault()
            setConfirmDelete(true)
          }}
        >
          <Field
            id="delete-password"
            type="password"
            label="Confirm your current password"
            value={deletePassword}
            onChange={(event) => setDeletePassword(event.target.value)}
            minLength={8}
            maxLength={72}
            required
          />
          <MutationNotice mutation={deleteMutation} />
          <button className="button button--danger">Delete account</button>
        </form>
      </section>

      <ConfirmDialog
        open={confirmDelete}
        title="Permanently delete account?"
        description="All available account data will be deleted. This action cannot be undone."
        confirmLabel="Delete account"
        busy={deleteMutation.isPending}
        onCancel={() => setConfirmDelete(false)}
        onConfirm={() => deleteMutation.mutate()}
      />
    </section>
  )
}
