import { useEffect, useRef } from 'react'
import { api } from './api'
import { Dialog } from './Dialog'
import { usePolling } from './hooks'

/** The latest log lines of whatever uses a port, refreshed while the window is open. */
export function PortLogsDialog({ port, onClose }: { port: number; onClose: () => void }) {
  const { data, error } = usePolling(() => api.portLogs(port), 5_000)
  const log = useRef<HTMLPreElement>(null)
  const atEnd = useRef(true)

  // Follow new lines, unless someone has scrolled up to read.
  useEffect(() => {
    if (log.current && atEnd.current) log.current.scrollTop = log.current.scrollHeight
  }, [data?.text])

  return (
    <Dialog title={data ? `Port ${port}: ${data.name}` : `Port ${port}`} onClose={onClose}>
      {data && <small>{data.source}</small>}
      {error && <p className="form-error" role="alert">{error}</p>}
      <pre ref={log} className="log-text" tabIndex={0} aria-label={`Logs of port ${port}`}
        onScroll={({ currentTarget: e }) => {
          atEnd.current = e.scrollHeight - e.scrollTop - e.clientHeight < 40
        }}>
        {data ? data.text || 'No log lines found. The program may write to its own log file.' : !error && 'Loading…'}
      </pre>
      <div className="dialog-actions">
        <span className="spacer" />
        <button className="button" onClick={onClose}>Close</button>
      </div>
    </Dialog>
  )
}
