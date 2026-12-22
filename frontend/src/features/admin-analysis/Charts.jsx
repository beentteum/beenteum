import { CONGESTION_LABELS } from '../admin-report/api'

const RANK = { LOW: 0, NORMAL: 1, HIGH: 2 }
const DAYS = ['월', '화', '수', '목', '금', '토', '일']
const Y = [200, 112, 24] // 여유, 보통, 혼잡
const x = (i) => 78 + i * 94

// null 에서 끊어지는 선
const path = (hourly, key) => hourly.reduce((d, h, i) => {
  if (!h[key]) return d
  return `${d}${i > 0 && hourly[i - 1][key] ? 'L' : 'M'}${x(i)} ${Y[RANK[h[key]]]} `
}, '')

// current: 기준 시각의 시(hour). 그 눈금만 진하게 표시한다
export function HourlyChart({ hourly, current }) {
  const label = hourly.map((h) => `${h.hour}시 현재 ${CONGESTION_LABELS[h.current] ?? '없음'}, 예상 ${CONGESTION_LABELS[h.expected] ?? '없음'}`).join('; ')
  return (
    <div className="analysis-scroll">
      <svg viewBox="0 0 960 244" className="analysis-chart" role="img" aria-label={label}>
        {hourly.map((h, i) => (!h.current && !h.expected
          ? <rect key={h.hour} x={x(i) - 47} y="12" width="94" height="200" className="analysis-empty" /> : null))}
        {['LOW', 'NORMAL', 'HIGH'].map((level, i) => (
          <g key={level}>
            <line x1="44" x2="936" y1={Y[i]} y2={Y[i]} className="analysis-grid" />
            <text x="12" y={Y[i] + 4}>{CONGESTION_LABELS[level]}</text>
          </g>
        ))}
        <path d={path(hourly, 'expected')} className="analysis-expected" />
        <path d={path(hourly, 'current')} className="analysis-current" />
        {hourly.map((h, i) => (
          <g key={h.hour}>
            {h.expected && <circle cx={x(i)} cy={Y[RANK[h.expected]]} r="3" className="analysis-expected-dot" />}
            {h.current && <circle cx={x(i)} cy={Y[RANK[h.current]]} r="5" className="analysis-current-dot" />}
            <text x={x(i)} y="236" textAnchor="middle" className={h.hour === current ? 'analysis-now' : undefined}>{String(h.hour).padStart(2, '0')}:00</text>
          </g>
        ))}
      </svg>
    </div>
  )
}

export function WeekdayPattern({ weekdays }) {
  return (
    <ul className="analysis-week">
      {weekdays.map((w) => (
        <li key={w.day}>
          <div className="analysis-bar">
            {w.level && <span className={`report-badge ${w.level}`} style={{ height: `${(RANK[w.level] + 1) * 33}%` }} />}
          </div>
          <strong>{DAYS[w.day - 1]}</strong>
          <small>{w.level ? `${CONGESTION_LABELS[w.level]} · ${w.count}건` : '없음'}</small>
        </li>
      ))}
    </ul>
  )
}
