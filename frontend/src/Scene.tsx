export type Phase = 'dawn' | 'day' | 'dusk' | 'night'

export function phaseOf(hour: number): Phase {
  if (hour >= 6 && hour < 9) return 'dawn'
  if (hour >= 9 && hour < 17) return 'day'
  if (hour >= 17 && hour < 21) return 'dusk'
  return 'night'
}

const STARS = [[80, 60], [190, 130], [310, 40], [420, 105], [540, 55], [650, 150], [735, 35], [830, 95], [860, 60],
  [1000, 50], [1090, 120], [1235, 45], [1310, 140], [1390, 75], [1180, 180], [480, 185], [250, 200]]

const Tree = ({ x, y, size }: { x: number; y: number; size: number }) => (
  <path className="tree" d="M0 0 L-13 0 L-5 -16 L-10 -16 L0 -38 L10 -16 L5 -16 L13 0 Z"
    transform={`translate(${x} ${y}) scale(${size})`} />
)

/** The house on the hill. Its windows are lit while the internet is up. */
export function Scene({ phase, lightsOn }: { phase: Phase; lightsOn: boolean }) {
  return (
    <svg className={`scene ${phase}`} viewBox="0 0 1440 420" preserveAspectRatio="xMaxYMax slice" aria-hidden="true">
      <defs>
        <linearGradient id="sky" x1="0" x2="0" y1="0" y2="1">
          <stop offset="0" className="sky-top" />
          <stop offset="0.68" className="sky-middle" />
          <stop offset="0.8" className="sky-low" />
        </linearGradient>
        <radialGradient id="window-glow">
          <stop offset="0" stopColor="#ffc861" stopOpacity="0.5" />
          <stop offset="1" stopColor="#ffc861" stopOpacity="0" />
        </radialGradient>
      </defs>
      <rect width="1440" height="420" fill="url(#sky)" />
      {phase === 'night' && STARS.map(([x, y], i) => (
        <circle key={i} cx={x} cy={y} r={i % 3 ? 1.2 : 2} fill="#fff" opacity={i % 2 ? 0.6 : 0.95} />
      ))}
      <circle className="sun-halo" cx="910" cy="215" r="74" />
      <circle className="sun" cx="910" cy="215" r="42" />
      <path className="hill-far" d="M0 330 C130 304 230 302 340 312 S560 325 700 270 S930 235 1060 272 S1290 300 1440 238 V420 H0 Z" />
      <path className="hill-middle" d="M0 345 C190 292 350 315 520 342 S810 350 960 318 S1240 268 1440 318 V420 H0 Z" />

      <g transform="translate(1130 304)">
        {lightsOn && phase !== 'day' && <ellipse cx="62" cy="-28" rx="135" ry="85" fill="url(#window-glow)" />}
        <path className="house-wall" d="M8 6 V-46 H116 V6 Z" />
        <path className="house-roof" d="M-4 -44 L26 -88 H98 L128 -44 Z" />
        <path className="house-roof" d="M84 -74 V-104 H98 V-74 Z" />
        <g className={lightsOn ? 'windows lit' : 'windows'}>
          <rect x="20" y="-34" width="22" height="20" rx="2" />
          <rect x="82" y="-34" width="22" height="20" rx="2" />
          <path d="M50 -72 h24 v16 h-24 z" />
        </g>
        <rect className="door" x="53" y="-34" width="18" height="40" rx="2" />
      </g>
      <Tree x={1085} y={314} size={1.5} />
      <Tree x={1058} y={320} size={1.05} />
      <Tree x={1288} y={310} size={1.8} />
      <Tree x={1322} y={314} size={1.25} />
      <Tree x={690} y={354} size={1.1} />
      <Tree x={718} y={356} size={0.8} />
      <path className="hill-near" d="M0 385 C260 335 430 385 690 362 S1010 305 1190 306 S1370 335 1440 345 V421 H0 Z" />
    </svg>
  )
}
