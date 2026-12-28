import { useState, type CSSProperties } from 'react'
import type { Service } from './api'
import { ServiceDialog } from './ServiceDialog'
import { ServiceIcon } from './ServiceIcon'

type Props = { admin: boolean; services?: Service[]; error?: string; refresh: () => Promise<void> }

export function ServicesPanel({ admin, services, error, refresh }: Props) {
  const [editing, setEditing] = useState<Service | 'new'>()
  const groups = Map.groupBy(services ?? [], (s) => s.category)

  return (
    <section className="services" aria-label="Services">
      {error && <p className="form-error" role="alert">{error}</p>}
      {services?.length === 0 && (
        <div className="card empty">
          <h2>Nothing here yet</h2>
          <p>
            {admin
              ? 'Add something you run at home, such as your router page, NAS or media server. You get a tile that opens it and shows whether it is online.'
              : 'The administrator can add services.'}
          </p>
          {admin && <button className="button primary" onClick={() => setEditing('new')}>Add service</button>}
        </div>
      )}
      {groups.size > 0 && (
        <div className="services-head">
          <h2>Services</h2>
          {admin && <button className="button primary" onClick={() => setEditing('new')}>Add service</button>}
        </div>
      )}
      {[...groups].map(([category, items]) => (
        <div className="group" key={category} style={{ '--tiles': items.length } as CSSProperties}>
          <h3 title={category}>{category}</h3>
          <ul className="tiles">
            {items.map((service) => (
              <ServiceTile key={service.id} service={service} onEdit={admin ? () => setEditing(service) : undefined} />
            ))}
          </ul>
        </div>
      ))}
      {editing && (
        <ServiceDialog
          service={editing === 'new' ? undefined : editing}
          categories={[...groups.keys()]}
          onClose={() => setEditing(undefined)}
          onSaved={refresh}
        />
      )}
    </section>
  )
}

function ServiceTile({ service, onEdit }: { service: Service; onEdit?: () => void }) {
  const latest = service.recentChecks[0]
  const state = !latest ? 'unknown' : latest.online ? 'online' : 'offline'
  const checks = service.recentChecks.toReversed()
  const failures = checks.filter((c) => !c.online).length

  return (
    <li className={`tile ${state}`}>
      <ServiceIcon name={service.name} />
      <div className="tile-text">
        <a href={service.url} target="_blank" rel="noreferrer">{service.name}</a>
        <span>{service.description ?? new URL(service.url).host}</span>
      </div>
      {onEdit && (
        <button className="edit" onClick={onEdit} aria-label={`Edit ${service.name}`} title="Edit">
          <svg viewBox="0 0 20 20" aria-hidden="true">
            <path d="M3 17l1-4L13.5 3.5a1.4 1.4 0 0 1 2 0l1 1a1.4 1.4 0 0 1 0 2L7 16l-4 1z" />
          </svg>
        </button>
      )}
      <div className="tile-state">
        <strong>{{ online: 'Online', offline: 'Offline', unknown: 'Not checked yet' }[state]}</strong>
        <span>
          {latest && !latest.online
            ? latest.detail
            : service.uptimePercent !== null && `${Math.floor(service.uptimePercent * 10) / 10}% up in 24 hours`}
        </span>
      </div>
      <div className="strip" role="img" aria-label={`${failures} of the last ${checks.length} checks failed`}>
        {Array.from({ length: 30 - checks.length }, (_, i) => <i key={i} />)}
        {checks.map((check) => (
          <i key={check.checkedAt} className={check.online ? 'online' : 'offline'} />
        ))}
      </div>
    </li>
  )
}
