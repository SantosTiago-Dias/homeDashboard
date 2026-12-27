import { api } from './api'
import { usePolling } from './hooks'

const gb = (bytes: number) => {
  const value = bytes / 1024 ** 3
  return value < 10 ? value.toFixed(1) : Math.round(value).toString()
}

function uptime(seconds: number) {
  const units: [number, string][] = [[Math.floor(seconds / 86400), 'day'], [Math.floor(seconds / 3600) % 24, 'hour'], [Math.floor(seconds / 60) % 60, 'minute']]
  const shown = units.filter(([n]) => n > 0).slice(0, 2)
  return shown.map(([n, unit]) => `${n} ${unit}${n === 1 ? '' : 's'}`).join(' ') || 'less than a minute'
}

export function ServerPanel() {
  const { data, error } = usePolling(api.server, 5_000)
  return (
    <section className="card server" aria-labelledby="server-title">
      <div className="card-head">
        <h2 id="server-title">{data?.computer ?? 'Server'}</h2>
        {data?.uptimeSeconds != null && !error && <p>Up for {uptime(data.uptimeSeconds)}</p>}
      </div>
      {error && <p className="form-error" role="alert">{error}</p>}
      {data && (
        <div className="rings">
          <Ring name="Processor" percent={data.cpuPercent} detail={`${data.cpuThreads} threads`} />
          <Ring name="Memory" percent={(100 * data.memoryUsedBytes) / data.memoryTotalBytes}
            detail={`${gb(data.memoryUsedBytes)} of ${gb(data.memoryTotalBytes)} GB`} />
          <Ring name="Disk" percent={(100 * data.diskUsedBytes) / data.diskTotalBytes}
            detail={`${gb(data.diskUsedBytes)} of ${gb(data.diskTotalBytes)} GB`} />
        </div>
      )}
      {data && !data.computer && (
        <p className="hint">These are the values of the machine Docker runs on. Start the agent to see the real computer.</p>
      )}
    </section>
  )
}

function Ring({ name, percent, detail }: { name: string; percent: number; detail: string }) {
  const value = Math.round(percent)
  const high = value >= 90
  return (
    <div className={high ? 'ring high' : 'ring'}>
      <div className="ring-dial" role="meter" aria-label={name} aria-valuenow={value} aria-valuemin={0} aria-valuemax={100}>
        <svg viewBox="0 0 100 100" aria-hidden="true">
          <circle cx="50" cy="50" r="43" pathLength="100" />
          <circle className="ring-value" cx="50" cy="50" r="43" pathLength="100" strokeDasharray={`${value} 100`} />
        </svg>
        <strong>{value}%</strong>
      </div>
      <div>
        <h3>{name}</h3>
        <p>{high ? `Very high, ${detail}` : detail}</p>
      </div>
    </div>
  )
}
