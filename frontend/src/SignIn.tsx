import type { FormEvent } from 'react'
import { api, ApiError } from './api'
import { useAction } from './hooks'
import { phaseOf, Scene } from './Scene'

export function SignIn({ setup, onSignedIn }: { setup: boolean; onSignedIn: () => Promise<void> }) {
  const { busy, error, run } = useAction()

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const form = new FormData(event.currentTarget)
    const username = String(form.get('username'))
    const password = String(form.get('password'))
    void run(async () => {
      if (setup) await api.setup(username, password)
      try {
        await api.login(username, password)
      } catch (e) {
        if (e instanceof ApiError && e.status === 401) throw new Error('That username and password do not match.')
        if (e instanceof ApiError && e.status === 429) throw new Error('Too many attempts. Wait a minute and try again.')
        throw e
      }
      await onSignedIn()
    })
  }

  return (
    <main className="entry">
      <Scene phase={phaseOf(new Date().getHours())} lightsOn />
      <form className="entry-panel" onSubmit={submit}>
        <h1>{setup ? 'Set up your dashboard' : 'Welcome home'}</h1>
        {setup && <p>Create the administrator account. You can add other people to the dashboard later.</p>}
        <label className="field">
          Username
          <input name="username" autoComplete="username" autoCapitalize="none" required autoFocus
            {...(setup && { minLength: 3, maxLength: 40 })} />
        </label>
        <label className="field">
          Password
          <input name="password" type="password" required
            autoComplete={setup ? 'new-password' : 'current-password'}
            {...(setup && { minLength: 10, maxLength: 72 })} />
          {setup && <small>At least 10 characters.</small>}
        </label>
        {error && <p className="form-error" role="alert">{error}</p>}
        <button className="button primary" disabled={busy}>{setup ? 'Create account' : 'Sign in'}</button>
      </form>
    </main>
  )
}
