import { useState } from 'react'
import { api, type ErrorEntry, type ErrorSource } from './api'
import { useAction, usePolling } from './hooks'

const SOURCES: Record<ErrorSource, string> = {
  SERVICE: 'Services',
  INTERNET: 'Internet',
  COMPUTER: 'Windows',
  DASHBOARD: 'Dashboard',
}

function when(iso: string) {
  const date = new Date(iso)
  const time = date.toLocaleTimeString('en-GB', { hour: '2-digit', minute: '2-digit' })
  if (date.toDateString() === new Date().toDateString()) return `Today ${time}`
  return `${date.toLocaleDateString('en-GB', { weekday: 'short', day: 'numeric', month: 'short' })} ${time}`
}

function duration(entry: ErrorEntry) {
  const minutes = Math.round((Date.parse(entry.endedAt!) - Date.parse(entry.startedAt)) / 60_000)
  if (minutes < 1) return 'under a minute'
  if (minutes < 60) return `${minutes} min`
  return `${Math.floor(minutes / 60)} h ${minutes % 60} min`
}

export function ErrorPanel() {
  const { data, error, refresh } = usePolling(api.errors, 15_000)
  const [source, setSource] = useState<ErrorSource>()
  const [confirming, setConfirming] = useState(false)
  const clearing = useAction()

  // The same error again and again becomes one line with a count. The list is newest first.
  const groups = [...Map.groupBy(
    (data ?? []).filter((entry) => !source || entry.source === source),
    (entry) => `${entry.source} ${entry.message}`)]

  return (
    <section className="card errors" aria-labelledby="errors-title">
      <div className="card-head">
        <h2 id="errors-title">Errors</h2>
        <div className="error-actions">
          <div className="segmented" role="group" aria-label="Show errors from">
            <button aria-pressed={!source} onClick={() => setSource(undefined)}>All</button>
            {(Object.keys(SOURCES) as ErrorSource[]).filter((key) =>
              // Windows errors are no longer collected; older ones can still be in the list.
              key !== 'COMPUTER' || data?.some((entry) => entry.source === key)).map((key) => (
              <button key={key} aria-pressed={source === key} onClick={() => setSource(key)}>{SOURCES[key]}</button>
            ))}
          </div>
          {data?.some((entry) => !entry.ongoing) && (confirming
            ? <button className="button danger" disabled={clearing.busy} onClick={() => clearing.run(async () => {
                await api.clearErrors()
                await refresh()
                setConfirming(false)
              })}>Clear all errors</button>
            : <button className="button" onClick={() => setConfirming(true)}>Clear</button>)}
        </div>
      </div>
      {(error ?? clearing.error) && <p className="form-error" role="alert">{error ?? clearing.error}</p>}
      {data && !groups.length && (
        <p className="hint">{source ? `No errors from ${SOURCES[source].toLowerCase()}.` : 'No errors. Anything that goes wrong will show up here.'}</p>
      )}
      <ul className="error-list">
        {groups.map(([key, entries]) => {
          const latest = entries[0]
          return (
            <li key={key}>
              <details className={latest.ongoing ? 'ongoing' : undefined}>
                <summary>
                  <span>{SOURCES[latest.source]}</span>
                  <strong>
                    {latest.message}
                    {entries.length > 1 && <b>{entries.length} times</b>}
                  </strong>
                  <span>
                    {latest.ongoing ? `Since ${when(latest.startedAt).replace('Today', 'today')}` : when(latest.startedAt)}
                    {latest.endedAt && `, lasted ${duration(latest)}`}
                  </span>
                </summary>
                <pre tabIndex={0}>
                  {latest.detail}
                  {entries.length > 1 && `\n\nHappened at:\n${entries.slice(0, 20).map((e) => when(e.startedAt)).join('\n')}`}
                </pre>
              </details>
            </li>
          )
        })}
      </ul>
    </section>
  )
}
