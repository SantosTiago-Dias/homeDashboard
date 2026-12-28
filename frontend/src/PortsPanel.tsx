import { useState } from 'react'
import { api, type ContainerPort, type Service } from './api'
import { PortLogsDialog } from './PortLogsDialog'
import { usePolling } from './hooks'
import { ServiceIcon } from './ServiceIcon'

type Row = { port: number; container?: ContainerPort; services: Service[] }

const THIS_COMPUTER = 'This computer'
const DEFAULT_PORTS: Record<string, number> = { 'http:': 80, 'https:': 443 }

/** Every known port with the services behind it, per device. This computer comes first. */
function portsByDevice(containers: ContainerPort[], services: Service[]) {
  // The dashboard runs on this computer, so the address it was opened with is this computer too.
  const local = new Set(['localhost', '127.0.0.1', '[::1]', 'host.docker.internal', location.hostname])
  const devices = new Map<string, Row[]>([
    [THIS_COMPUTER, containers.map((container) => ({ port: container.port, container, services: [] }))],
  ])
  for (const service of services) {
    for (const address of [service.url, service.checkUrl]) {
      const url = address ? URL.parse(address) : null
      const port = url && (Number(url.port) || DEFAULT_PORTS[url.protocol])
      if (!port) continue
      const device = local.has(url.hostname) ? THIS_COMPUTER : url.hostname
      const rows = devices.get(device) ?? []
      devices.set(device, rows)
      let row = rows.find((r) => r.port === port)
      if (!row) rows.push(row = { port, services: [] })
      if (!row.services.includes(service)) row.services.push(service)
    }
  }
  for (const rows of devices.values()) rows.sort((a, b) => a.port - b.port)
  return [...devices].filter(([, rows]) => rows.length)
}

export function PortsPanel({ services }: { services: Service[] }) {
  const { data, error } = usePolling(api.ports, 60_000)
  const [openPort, setOpenPort] = useState<number>()
  const devices = portsByDevice(data ?? [], services)

  return (
    <section className="card ports-panel" aria-labelledby="ports-title">
      <div className="card-head">
        <h2 id="ports-title">Ports and services</h2>
        <p>Select a port to see its logs. The list is updated every day at 03:00</p>
      </div>
      {error && <p className="form-error" role="alert">{error}</p>}
      {data && !devices.length && <p className="hint">No ports yet. Add a service, or run the agent container.</p>}
      <ul className="devices">
        {devices.map(([device, rows]) => (
          <li key={device} className="device">
            <h3>{device}</h3>
            <ul>
              {rows.map((row) => (
                <li key={`${row.port} ${row.container?.container}`} className="port-row">
                  {row.container ? (
                    <button className={row.container.openToNetwork ? 'port' : 'port local'}
                      aria-label={`Logs of port ${row.port}, ${row.container.container}`}
                      title={row.container.openToNetwork ? 'Show logs' : 'Show logs. Only this computer can reach this port'}
                      onClick={() => setOpenPort(row.port)}>
                      {row.port}
                    </button>
                  ) : <span className="port">{row.port}</span>}
                  <div className="port-users">
                    {row.container && <span className="port-container">{row.container.container}</span>}
                    {row.services.map((service) => (
                      <a key={service.id} className="port-service" href={service.url} target="_blank" rel="noreferrer">
                        <ServiceIcon name={service.name} />
                        <span>{service.name}</span>
                      </a>
                    ))}
                  </div>
                </li>
              ))}
            </ul>
          </li>
        ))}
      </ul>
      {openPort !== undefined && <PortLogsDialog port={openPort} onClose={() => setOpenPort(undefined)} />}
    </section>
  )
}
