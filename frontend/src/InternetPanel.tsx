import type { Internet, Range } from './api'
import { LineChart } from './LineChart'

export type RangeOption = { value: Range; label: string; phrase: string; ms: number }
export const RANGES: RangeOption[] = [
  { value: 'HOUR', label: '1 hour', phrase: 'hour', ms: 3600_000 },
  { value: 'DAY', label: '24 hours', phrase: '24 hours', ms: 24 * 3600_000 },
  { value: 'WEEK', label: '7 days', phrase: '7 days', ms: 7 * 24 * 3600_000 },
]

const LATENCY = '#ffc861'

type Props = {
  range: RangeOption
  onRange: (range: RangeOption) => void
  loaded?: { range: RangeOption; at: number; data: Internet }
  error?: string
}

export function InternetPanel({ range, onRange, loaded, error }: Props) {
  const data = loaded?.data
  const end = loaded?.at ?? Date.now()
  const shownRange = loaded?.range ?? range
  const latency = data?.latency ?? []
  const current = data?.latest?.latencyMs
  const failed = latency.reduce((sum, p) => sum + p.failed, 0)
  const total = latency.reduce((sum, p) => sum + p.total, 0)
  const bucketMs = (data?.bucketSeconds ?? 30) * 1000

  return (
    <section className="card latency" aria-labelledby="internet-title">
      <div className="card-head">
        <h2 id="internet-title">Internet</h2>
        <div className="segmented" role="group" aria-label="Time range">
          {RANGES.map((option) => (
            <button key={option.value} aria-pressed={option.value === range.value} onClick={() => onRange(option)}>
              {option.label}
            </button>
          ))}
        </div>
      </div>
      <p className="reading">
        <strong>{current ?? '–'}<small> ms</small></strong>
        <span>
          Response time.{' '}
          {error ?? (total > 0 && (failed === 0
            ? `No failed checks in the last ${shownRange.phrase}.`
            : `${failed} of ${total} checks failed in the last ${shownRange.phrase}.`))}
        </span>
      </p>
      <LineChart
        label={`Internet response time in milliseconds over the last ${shownRange.phrase}`}
        empty="The first measurement arrives within a minute."
        times={latency.map((p) => Date.parse(p.time))}
        series={[{ label: 'Response time', color: LATENCY, values: latency.map((p) => p.latencyMs) }]}
        unit="ms" start={end - shownRange.ms} end={end} height={210} maxGapMs={bucketMs * 3} fill
        outages={{ indexes: latency.flatMap((p, i) => (p.failed ? [i] : [])), widthMs: bucketMs }}
        note={(i) => (latency[i].failed ? `${latency[i].failed} of ${latency[i].total} checks failed` : undefined)}
      />
    </section>
  )
}
