import type { Service } from './api'
import { ServiceIcon } from './ServiceIcon'

/** The router is a service like any other, if someone has added it. */
function findRouter(services: Service[]) {
  return services.find((s) => /\b(router|gateway)\b/i.test(s.name))
    ?? services.find((s) => /^(192\.168|10\.\d+|172\.(1[6-9]|2\d|3[01]))\.\d+\.1$/.test(new URL(s.url).hostname))
}

function stateOf(service: Service) {
  const latest = service.recentChecks[0]
  if (!latest) return { state: 'unknown', text: 'Not checked yet' }
  if (!latest.online) return { state: 'offline', text: 'Offline' }
  return { state: 'online', text: latest.responseMs === null ? 'Online' : `${latest.responseMs} ms` }
}

/** A map with a line from the main router to every service. */
export function NetworkPanel({ services }: { services: Service[] }) {
  const router = findRouter(services)
  const others = services.filter((s) => s !== router)
  if (!others.length) return null
  const middle = others.length / 2

  return (
    <section className="card" aria-labelledby="network-title">
      <div className="card-head">
        <h2 id="network-title">Network</h2>
        <p>From the main router to every service</p>
      </div>
      <div className="network">
        <div className={`router ${router ? stateOf(router).state : ''}`}>
          <svg viewBox="0 0 48 48" aria-hidden="true">
            <rect x="5" y="27" width="38" height="13" rx="4" />
            <path d="M13 27V12M35 27V12M12 33.5h.01M18 33.5h.01M28 33.5h8M19 19a7 7 0 0 1 10 0" />
          </svg>
          {router
            ? <a href={router.url} target="_blank" rel="noreferrer">{router.name}</a>
            : <strong>Main router</strong>}
          {router && <small>{stateOf(router).text}</small>}
        </div>
        {/* One unit of height per service, stretched to the height of the list. */}
        <svg className="wires" viewBox={`0 0 100 ${others.length}`} preserveAspectRatio="none" aria-hidden="true">
          {others.map((service, i) => (
            <path key={service.id} className={stateOf(service).state}
              d={`M0,${middle} C55,${middle} 45,${i + 0.5} 100,${i + 0.5}`} />
          ))}
        </svg>
        <ul>
          {others.map((service) => {
            const { state, text } = stateOf(service)
            return (
              <li key={service.id} className={state}>
                <ServiceIcon name={service.name} />
                <a href={service.url} target="_blank" rel="noreferrer">{service.name}</a>
                <span className="network-host">{new URL(service.url).host}</span>
                <span className="network-state">{text}</span>
              </li>
            )
          })}
        </ul>
      </div>
    </section>
  )
}
