import { useState, type FormEvent } from 'react'
import { api } from './api'
import { Dialog } from './Dialog'
import { useAction, usePolling } from './hooks'

export function PeopleDialog({ me, onClose }: { me: string; onClose: () => void }) {
  const { data: people, error: loadError, refresh } = usePolling(api.people, 60_000)
  const { busy, error, run } = useAction()
  const [confirming, setConfirming] = useState<number>()

  function add(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const form = event.currentTarget
    const values = new FormData(form)
    void run(async () => {
      await api.addPerson(String(values.get('username')), String(values.get('password')))
      form.reset()
      await refresh()
    })
  }

  return (
    <Dialog title="People" onClose={onClose}>
      <ul className="people">
        {people?.map((person) => (
          <li key={person.id}>
            <span>{person.username}</span>
            <small>{person.role === 'ADMIN' ? 'Administrator' : 'Can view'}</small>
            {person.username !== me && (confirming === person.id
              ? <button className="button danger" disabled={busy} onClick={() => run(async () => {
                  await api.removePerson(person.id)
                  await refresh()
                })}>Remove and sign out</button>
              : <button className="button" onClick={() => setConfirming(person.id)}
                  aria-label={`Remove ${person.username}`}>Remove</button>)}
          </li>
        ))}
      </ul>
      <form onSubmit={add}>
        <h3>Add someone</h3>
        <p>They can see the dashboard but not change it. They can replace this password after signing in.</p>
        <label className="field">
          Username
          <input name="username" required minLength={3} maxLength={40} autoComplete="off" autoCapitalize="none" />
        </label>
        <label className="field">
          Password
          <input name="password" type="password" required minLength={10} maxLength={72} autoComplete="new-password" />
          <small>At least 10 characters.</small>
        </label>
        {(error ?? loadError) && <p className="form-error" role="alert">{error ?? loadError}</p>}
        <div className="dialog-actions">
          <span className="spacer" />
          <button type="button" className="button" onClick={onClose}>Close</button>
          <button className="button primary" disabled={busy}>Add person</button>
        </div>
      </form>
    </Dialog>
  )
}

export function PasswordDialog({ onClose }: { onClose: () => void }) {
  const { busy, error, run } = useAction()

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const values = new FormData(event.currentTarget)
    void run(async () => {
      await api.changePassword(String(values.get('current')), String(values.get('new')))
      onClose()
    })
  }

  return (
    <Dialog title="Change password" onClose={onClose}>
      <form onSubmit={submit}>
        <label className="field">
          Current password
          <input name="current" type="password" required autoComplete="current-password" />
        </label>
        <label className="field">
          New password
          <input name="new" type="password" required minLength={10} maxLength={72} autoComplete="new-password" />
          <small>At least 10 characters.</small>
        </label>
        {error && <p className="form-error" role="alert">{error}</p>}
        <div className="dialog-actions">
          <span className="spacer" />
          <button type="button" className="button" onClick={onClose}>Cancel</button>
          <button className="button primary" disabled={busy}>Change password</button>
        </div>
      </form>
    </Dialog>
  )
}
