import { useEffect, useState } from 'react'
import { PasswordDialog, PeopleDialog } from './AccountDialogs'
import { api, type CurrentUser, type Internet, type Service } from './api'
import { ErrorPanel } from './ErrorPanel'
import { usePolling } from './hooks'
import { InternetPanel, RANGES } from './InternetPanel'
import { NetworkPanel } from './NetworkPanel'
import { PortsPanel } from './PortsPanel'
import { phaseOf, Scene } from './Scene'
import { ServerPanel } from './ServerPanel'
import { ServicesPanel } from './ServicesPanel'

const GREETINGS = { dawn: 'Good morning', day: 'Hello', dusk: 'Good evening', night: 'Good evening' }

function useClock() {
  const [now, setNow] = useState(() => new Date())
  useEffect(() => {
    const timer = setInterval(() => setNow(new Date()), 1000)
    return () => clearInterval(timer)
  }, [])
  return now
}

function internetState(data: Internet | undefined) {
  if (!data?.latest) return 'unknown'
  if (Date.now() - Date.parse(data.latest.time) > 5 * 60_000) return 'stale'
  return data.latest.latencyMs === null ? 'down' : 'up'
}

function summary(internet: ReturnType<typeof internetState>, services: Service[] | undefined) {
  const connection = {
    up: 'The internet is up',
    down: 'The internet is down',
    stale: 'Internet measurements have stopped',
    unknown: 'Checking the internet',
  }[internet]
  if (!services?.length) return `${connection}.`
  const offline = services.filter((s) => s.recentChecks[0]?.online === false)
  if (!offline.length) return `${connection} and all your services are online.`
  return `${connection}. ${offline.length === 1 ? `${offline[0].name} is` : `${offline.length} services are`} offline.`
}

export function Dashboard({ user, onSignOut }: { user: CurrentUser; onSignOut: () => Promise<void> }) {
  const [dialog, setDialog] = useState<'people' | 'password'>()
  const [range, setRange] = useState(RANGES[0])
  const now = useClock()
  const phase = phaseOf(now.getHours())
  const services = usePolling(api.services, 15_000)
  // The range is kept with the data, so an old answer is never drawn on the new time axis.
  const internet = usePolling(
    async () => ({ range, at: Date.now(), data: await api.internet(range.value) }), 15_000, range.value)
  const connection = internetState(internet.data?.data)

  async function signOut() {
    // If this fails, reloading the sign-in state shows what is really the case.
    await api.logout().catch(() => {})
    await onSignOut()
  }

  return (
    <>
      <header className="hero">
        <Scene phase={phase} lightsOn={connection === 'up'} />
        <nav aria-label="Account">
          {user.admin && <button className="button glass" onClick={() => setDialog('people')}>People</button>}
          <button className="button glass" onClick={() => setDialog('password')}>Password</button>
          <button className="button glass" onClick={signOut}>Sign out</button>
        </nav>
        <div className="hero-text">
          <time className="clock">{now.toLocaleTimeString('en-GB', { hour: '2-digit', minute: '2-digit' })}</time>
          <h1>{GREETINGS[phase]}, {user.username}</h1>
          <p>{summary(connection, services.data)}</p>
        </div>
      </header>
      <main className="content">
        <ServicesPanel admin={user.admin} services={services.data} error={services.error} refresh={services.refresh} />
        <div className="widgets">
          <InternetPanel range={range} onRange={setRange}
            loaded={internet.data} error={internet.error} />
          <ServerPanel />
        </div>
        <NetworkPanel services={services.data ?? []} />
        {user.admin && <ErrorPanel />}
        {user.admin && <PortsPanel services={services.data ?? []} />}
      </main>
      {dialog === 'people' && <PeopleDialog me={user.username} onClose={() => setDialog(undefined)} />}
      {dialog === 'password' && <PasswordDialog onClose={() => setDialog(undefined)} />}
    </>
  )
}
