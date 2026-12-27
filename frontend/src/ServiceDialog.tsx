import { useState, type FormEvent } from 'react'
import { api, type Service, type ServiceForm } from './api'
import { Dialog } from './Dialog'
import { useAction } from './hooks'

type Props = {
  service?: Service
  categories: string[]
  onClose: () => void
  onSaved: () => Promise<void>
}

export function ServiceDialog({ service, categories, onClose, onSaved }: Props) {
  const { busy, error, run } = useAction()
  const [confirming, setConfirming] = useState(false)

  function finish(action: () => Promise<void>) {
    void run(async () => {
      await action()
      await onSaved()
      onClose()
    })
  }

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const form = Object.fromEntries(new FormData(event.currentTarget)) as ServiceForm
    finish(() => (service ? api.updateService(service.id, form) : api.createService(form)))
  }

  return (
    <Dialog title={service ? `Edit ${service.name}` : 'Add service'} onClose={onClose}>
      <form onSubmit={submit}>
        <label className="field">
          Name
          <input name="name" defaultValue={service?.name} required maxLength={60} />
        </label>
        <label className="field">
          Link to open
          <input name="url" type="url" defaultValue={service?.url} required maxLength={500} placeholder="http://192.168.1.10:8096" />
        </label>
        <label className="field">
          Group
          <input name="category" defaultValue={service?.category} required maxLength={40} list="categories" placeholder="Media" />
          <datalist id="categories">{categories.map((c) => <option key={c} value={c} />)}</datalist>
        </label>
        <label className="field">
          Description (optional)
          <input name="description" defaultValue={service?.description ?? ''} maxLength={140} />
        </label>
        <label className="field">
          Different address to check (optional)
          <input name="checkUrl" defaultValue={service?.checkUrl ?? ''} maxLength={500} placeholder="tcp://192.168.1.10:22" />
          <small>Leave empty to check the link. Use tcp://address:port for things without a web page, such as a server's SSH port.</small>
        </label>
        {error && <p className="form-error" role="alert">{error}</p>}
        <div className="dialog-actions">
          {service && (confirming
            ? <button type="button" className="button danger" disabled={busy}
                onClick={() => finish(() => api.deleteService(service.id))}>Delete with its history</button>
            : <button type="button" className="button" onClick={() => setConfirming(true)}>Delete</button>)}
          <span className="spacer" />
          <button type="button" className="button" onClick={onClose}>Cancel</button>
          <button className="button primary" disabled={busy}>{service ? 'Save changes' : 'Add service'}</button>
        </div>
      </form>
    </Dialog>
  )
}
