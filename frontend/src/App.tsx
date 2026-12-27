import { useCallback, useEffect, useState } from 'react'
import { api, setSignedOutHandler, type AuthState } from './api'
import { Dashboard } from './Dashboard'
import { errorMessage } from './hooks'
import { SignIn } from './SignIn'

export function App() {
  const [auth, setAuth] = useState<AuthState>()
  const [error, setError] = useState<string>()

  const loadAuth = useCallback(async () => {
    try {
      setAuth(await api.authState())
      setError(undefined)
    } catch (e) {
      setError(errorMessage(e))
    }
  }, [])

  useEffect(() => {
    setSignedOutHandler(() => setAuth({ setupRequired: false, user: null }))
    void loadAuth()
  }, [loadAuth])

  if (error) {
    return (
      <main className="entry">
        <div className="entry-panel">
          <p role="alert">{error}</p>
          <button className="button primary" onClick={loadAuth}>Try again</button>
        </div>
      </main>
    )
  }
  if (!auth) return null
  if (!auth.user) return <SignIn key={String(auth.setupRequired)} setup={auth.setupRequired} onSignedIn={loadAuth} />
  return <Dashboard user={auth.user} onSignOut={loadAuth} />
}
