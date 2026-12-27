import { useLayoutEffect, useRef, useState } from 'react'
import { api, type Port, type Program } from './api'
import { usePolling } from './hooks'

type Connection = 'up' | 'down' | 'stale' | 'unknown'
type Line = { d: string; className: string; width: number }

function rate(bytes: number) {
  return bytes >= 1e6 ? `${(bytes / 1e6).toFixed(1)} MB/s` : `${Math.round(bytes / 1e3)} KB/s`
}

const count = (n: number, noun: string) => `${n} ${noun}${n === 1 ? '' : 's'}`

/** A map from the internet to the programs using it, then the programs that only have open ports. */
export function NetworkPanel({ connection }: { connection: Connection }) {
  const { data, error } = usePolling(api.network, 10_000)
  const [showSystem, setShowSystem] = useState(false)
  const [selected, setSelected] = useState<string>()

  const all = data?.programs ?? []
  const programs = all.filter((p) => showSystem || !p.system)
  const online = programs.filter((p) => p.internetConnections > 0)
    .sort((a, b) => b.internetConnections - a.internetConnections || a.name.localeCompare(b.name))
  const local = programs.filter((p) => p.internetConnections === 0)
    .sort((a, b) => a.name.localeCompare(b.name))
  const hidden = all.filter((p) => p.system).length
  const { map, lines } = useLines(online, connection, !!data?.computer)
  const internet = data?.internet
  const selection = { selected, onSelect: (key: string) => setSelected(key === selected ? undefined : key) }

  return (
    <section className="card network" aria-labelledby="network-title">
      <div className="card-head">
        <h2 id="network-title">Ports and connections</h2>
        {hidden > 0 && (
          <button className="button" aria-pressed={showSystem} onClick={() => setShowSystem(!showSystem)}>
            {showSystem ? 'Hide Windows programs' : `Show ${count(hidden, 'Windows program')}`}
          </button>
        )}
      </div>
      {error && <p className="form-error" role="alert">{error}</p>}
      {data && !data.computer && (
        <p className="hint">
          Start the agent on this computer to see its ports: double-click start-agent.cmd in the project's agent folder.
          The map appears within half a minute.
        </p>
      )}
      {data?.computer && (
        <>
          <p className="network-lead">Which program uses each port, and which programs are using the internet. Select a port to see who is connected.</p>
          <div className="map" ref={map}>
            <svg className="map-lines" aria-hidden="true">
              {lines.map((line, i) => <path key={i} d={line.d} className={line.className} style={{ strokeWidth: line.width }} />)}
            </svg>
            <div className="trunk">
              <div className="node" data-node>
                <strong>Internet</strong>
                <span>{{ up: 'Up', down: 'Down', stale: 'Not measured', unknown: 'Checking' }[connection]}</span>
              </div>
            </div>
            <div className="trunk">
              <div className="node main" data-node>
                <strong>{internet ? internet.adapter : 'No connection'}</strong>
                <span>Main internet</span>
                {internet && <span>Router {internet.gateway}</span>}
                {internet?.receiveBytesPerSecond != null && <span>Down {rate(internet.receiveBytesPerSecond)}</span>}
                {internet?.sendBytesPerSecond != null && <span>Up {rate(internet.sendBytesPerSecond)}</span>}
              </div>
            </div>
            <div className="trunk">
              <div className="node" data-node>
                <strong>{data.computer}</strong>
                <span>{internet?.address}</span>
                <span>{count(all.reduce((sum, p) => sum + p.ports.length, 0), 'open port')}</span>
              </div>
            </div>
            <ul className="programs">
              {online.map((program) => <ProgramRow key={program.name} program={program} {...selection} />)}
            </ul>
          </div>
          {local.length > 0 && (
            <>
              <h3 className="local-title">Open ports, but not using the internet</h3>
              <ul className="local-programs">
                {local.map((program) => <ProgramRow key={program.name} program={program} {...selection} />)}
              </ul>
            </>
          )}
          <div className="map-foot">
            <span><i className="map-key" />Port accepts connections from your network</span>
            <span><i className="map-key local" />Port is only for this computer</span>
            <span>Thicker lines mean more internet connections</span>
          </div>
        </>
      )}
    </section>
  )
}

type RowProps = { program: Program; selected?: string; onSelect: (key: string) => void }

function ProgramRow({ program, selected, onSelect }: RowProps) {
  const keyOf = (port: Port) => `${program.name}:${port.port}`
  const detail = program.ports.find((port) => keyOf(port) === selected)
  return (
    <li className="node program">
      <div>
        <strong>{program.name}</strong>
        {program.internetConnections > 0 && <span>{count(program.internetConnections, 'internet connection')}</span>}
      </div>
      <div className="ports">
        {program.ports.map((port) => (
          <button key={port.port} className={port.openToNetwork ? 'port open' : 'port'}
            aria-pressed={port === detail} onClick={() => onSelect(keyOf(port))}>
            {port.port}{port.container && ` ${port.container}`}
          </button>
        ))}
      </div>
      {detail && (
        <p className="port-detail" role="status">
          Port {detail.port} is used by {program.name}
          {detail.container && ` for the Docker container ${detail.container}`}.{' '}
          {detail.openToNetwork
            ? 'Other devices in your network can reach it if the Windows firewall allows it.'
            : 'Only this computer can reach it.'}{' '}
          {detail.clients.length ? `Connected now: ${detail.clients.join(', ')}.` : 'Nobody is connected right now.'}
        </p>
      )}
    </li>
  )
}

/** Draws curves between the boxes, wherever the layout has put them. */
function useLines(programs: Program[], connection: Connection, hasMap: boolean) {
  const map = useRef<HTMLDivElement>(null)
  const [lines, setLines] = useState<Line[]>([])

  useLayoutEffect(() => {
    const element = map.current
    if (!element) return
    const draw = () => {
      const origin = element.getBoundingClientRect()
      const box = (node: Element) => {
        const r = node.getBoundingClientRect()
        return { left: r.left - origin.left, right: r.right - origin.left, middle: r.top - origin.top + r.height / 2 }
      }
      const curve = (from: ReturnType<typeof box>, to: ReturnType<typeof box>) => {
        const half = (from.right + to.left) / 2
        return `M${from.right},${from.middle} C${half},${from.middle} ${half},${to.middle} ${to.left},${to.middle}`
      }
      const trunk = [...element.querySelectorAll('[data-node]')].map(box)
      const rows = [...element.querySelectorAll('.program')].map(box)
      setLines([
        { d: curve(trunk[0], trunk[1]), className: connection === 'down' ? 'broken' : 'active', width: 4 },
        { d: curve(trunk[1], trunk[2]), className: 'active', width: 4 },
        ...rows.map((row, i) => {
          const used = programs[i]?.internetConnections ?? 0
          return { d: curve(trunk[2], row), className: used ? 'active' : '', width: used ? Math.min(6, 1.5 + Math.sqrt(used) * 0.7) : 1.5 }
        }),
      ])
    }
    draw()
    // Also fires when a port's details open and push the other rows down.
    const observer = new ResizeObserver(draw)
    observer.observe(element)
    return () => observer.disconnect()
  }, [connection, hasMap, JSON.stringify(programs.map((p) => [p.name, p.internetConnections]))])

  return { map, lines }
}
