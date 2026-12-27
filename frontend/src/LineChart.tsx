import { useEffect, useId, useRef, useState, type KeyboardEvent, type PointerEvent } from 'react'

export type Series = { label: string; color: string; values: (number | null)[] }

type Props = {
  /** Describes the chart for screen readers. */
  label: string
  /** Shown in place of the chart while there is no data. */
  empty: string
  times: number[]
  series: Series[]
  unit: string
  start: number
  end: number
  height: number
  /** Points further apart than this are not joined: nothing was measured in between. */
  maxGapMs?: number
  /** Fills the area under the line. Only for a single series. */
  fill?: boolean
  /** Extra tooltip line for one point. */
  note?: (index: number) => string | undefined
  /** Indexes shaded as an outage, and how wide each one is. */
  outages?: { indexes: number[]; widthMs: number }
}

const PAD = { top: 10, right: 12, bottom: 24, left: 44 }

function niceMax(value: number) {
  const magnitude = 10 ** Math.floor(Math.log10(Math.max(value, 1)))
  return [1, 2, 4, 5, 8, 10].map((n) => n * magnitude).find((n) => n >= value) ?? value
}

function formatTime(time: number, spanMs: number) {
  const twoDays = 48 * 3600_000
  return new Intl.DateTimeFormat('en-GB', spanMs > twoDays
    ? { weekday: 'short', day: 'numeric' }
    : { hour: '2-digit', minute: '2-digit' }).format(time)
}

const formatMoment = (time: number) =>
  new Intl.DateTimeFormat('en-GB', { weekday: 'short', hour: '2-digit', minute: '2-digit' }).format(time)

export function LineChart({ label, empty, times, series, unit, start, end, height, maxGapMs, fill, note, outages }: Props) {
  const box = useRef<HTMLDivElement>(null)
  const [width, setWidth] = useState(0)
  const [active, setActive] = useState<number>()
  const [asTable, setAsTable] = useState(false)
  const clipId = useId()

  useEffect(() => {
    const observer = new ResizeObserver(([entry]) => setWidth(entry.contentRect.width))
    observer.observe(box.current!)
    return () => observer.disconnect()
  }, [times.length === 0]) // the empty message and the chart are different elements

  const max = niceMax(Math.max(0, ...series.flatMap((s) => s.values.map((v) => v ?? 0))))
  const plotWidth = Math.max(0, width - PAD.left - PAD.right)
  const plotHeight = height - PAD.top - PAD.bottom
  const x = (time: number) => PAD.left + ((time - start) / (end - start)) * plotWidth
  const y = (value: number) => PAD.top + plotHeight - (value / max) * plotHeight
  const xTickCount = Math.max(2, Math.min(7, Math.floor(plotWidth / 90)))
  const xTicks = Array.from({ length: xTickCount }, (_, i) => start + ((end - start) * i) / (xTickCount - 1))

  function path(values: (number | null)[]) {
    let d = ''
    let previous: number | undefined
    values.forEach((value, i) => {
      if (value === null) {
        previous = undefined
        return
      }
      const joined = previous !== undefined && (!maxGapMs || times[i] - previous <= maxGapMs)
      // "h0" gives a lone point a visible round cap.
      d += `${joined ? 'L' : 'M'}${x(times[i]).toFixed(1)},${y(value).toFixed(1)}${joined ? '' : 'h0'}`
      previous = times[i]
    })
    return d
  }

  /** One closed shape under each unbroken piece of the line. */
  function area(values: (number | null)[]) {
    return path(values).split('M').filter((piece) => piece.includes('L')).map((piece) => {
      const points = piece.replace('h0', '')
      const firstX = points.split(',')[0]
      const lastX = points.split('L').at(-1)!.split(',')[0]
      return `M${points}L${lastX},${y(0)}L${firstX},${y(0)}Z`
    }).join('')
  }

  function pointAt(event: PointerEvent<SVGSVGElement>) {
    if (!times.length) return
    const pointerX = event.clientX - event.currentTarget.getBoundingClientRect().left
    let nearest = 0
    times.forEach((time, i) => {
      if (Math.abs(x(time) - pointerX) < Math.abs(x(times[nearest]) - pointerX)) nearest = i
    })
    setActive(nearest)
  }

  function moveWithKeys(event: KeyboardEvent) {
    const step = { ArrowLeft: -1, ArrowRight: 1 }[event.key]
    if (!step || !times.length) return
    event.preventDefault()
    setActive((current) => Math.min(times.length - 1, Math.max(0, (current ?? times.length) + step)))
  }

  const describe = (value: number | null) => (value === null ? 'no answer' : `${Math.round(value)} ${unit}`)
  const shown = active !== undefined && active < times.length ? active : undefined

  if (!times.length) {
    return <div className="chart chart-empty" ref={box} style={{ height }}>{empty}</div>
  }

  return (
    <div className="chart" ref={box}>
      {asTable ? (
        <div className="chart-table" style={{ height }} tabIndex={0} role="region" aria-label={label}>
          <table>
            <thead>
              <tr>
                <th scope="col">Time</th>
                {series.map((s) => <th scope="col" key={s.label}>{s.label}</th>)}
              </tr>
            </thead>
            <tbody>
              {times.map((time, i) => (
                <tr key={time}>
                  <td>{formatMoment(time)}</td>
                  {series.map((s) => <td key={s.label}>{describe(s.values[i])}</td>)}
                </tr>
              )).reverse()}
            </tbody>
          </table>
        </div>
      ) : (
        <svg width={width} height={height} role="img" aria-label={label} tabIndex={0}
          onPointerMove={pointAt} onPointerDown={pointAt} onPointerLeave={() => setActive(undefined)}
          onKeyDown={moveWithKeys} onBlur={() => setActive(undefined)}>
          <clipPath id={clipId}>
            <rect x={PAD.left - 5} y={0} width={plotWidth + 10} height={height} />
          </clipPath>
          {[0, max / 2, max].map((tick) => (
            <g key={tick}>
              <line className="grid" x1={PAD.left} x2={PAD.left + plotWidth} y1={y(tick)} y2={y(tick)} />
              <text className="tick" x={PAD.left - 8} y={y(tick) + 4} textAnchor="end">{tick}</text>
            </g>
          ))}
          {xTicks.map((tick, i) => (
            <text className="tick" key={i} x={x(tick)} y={height - 4}
              textAnchor={i === 0 ? 'start' : i === xTicks.length - 1 ? 'end' : 'middle'}>
              {formatTime(tick, end - start)}
            </text>
          ))}
          <g clipPath={`url(#${clipId})`}>
            {outages?.indexes.map((i) => (
              <rect className="outage" key={times[i]} x={x(times[i])} y={PAD.top} height={plotHeight}
                width={Math.max(2, (outages.widthMs / (end - start)) * plotWidth)} />
            ))}
            {fill && <path d={area(series[0].values)} fill={series[0].color} opacity={0.14} />}
            {series.map((s) => <path key={s.label} className="line" d={path(s.values)} stroke={s.color} />)}
          </g>
          {shown !== undefined && (
            <g>
              <line className="crosshair" x1={x(times[shown])} x2={x(times[shown])} y1={PAD.top} y2={PAD.top + plotHeight} />
              {series.map((s) => s.values[shown] !== null && (
                <circle className="dot" key={s.label} cx={x(times[shown])} cy={y(s.values[shown]!)} r={5} fill={s.color} />
              ))}
            </g>
          )}
        </svg>
      )}
      {shown !== undefined && !asTable && (
        <div className="tooltip" role="status"
          style={x(times[shown]) > width / 2
            ? { right: width - x(times[shown]) + 12 }
            : { left: x(times[shown]) + 12 }}>
          <span>{formatMoment(times[shown])}</span>
          {series.map((s) => (
            <span key={s.label} className="tooltip-row">
              <i style={{ background: s.color }} />
              <strong>{describe(s.values[shown])}</strong> {s.label.toLowerCase()}
            </span>
          ))}
          {note?.(shown) && <span>{note(shown)}</span>}
        </div>
      )}
      <button className="link-button chart-toggle" onClick={() => setAsTable(!asTable)}>
        {asTable ? 'Show as chart' : 'Show as table'}
      </button>
    </div>
  )
}
