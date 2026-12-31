const R = 54
const LENGTH = 2 * Math.PI * R

// items: [{ label, value, color }]. 값은 범례에도 적어 색만으로 구분하지 않는다
export function Donut({ items }) {
  const total = items.reduce((sum, item) => sum + item.value, 0)
  const parts = items.filter((item) => item.value > 0)
  const gap = parts.length > 1 ? 2 : 0

  return (
    <div className="dashboard-donut">
      <svg viewBox="0 0 144 144" role="img" aria-label={items.map((i) => `${i.label} ${i.value}건`).join(', ')}>
        <circle cx="72" cy="72" r={R} className="dashboard-track" />
        {parts.map((item, index) => {
          const before = parts.slice(0, index).reduce((sum, part) => sum + part.value, 0)
          return (
            <circle key={item.label} cx="72" cy="72" r={R} fill="none" stroke={item.color} strokeWidth="20"
              strokeDasharray={`${Math.max(1, (item.value / total) * LENGTH - gap)} ${LENGTH}`}
              strokeDashoffset={-(before / total) * LENGTH} transform="rotate(-90 72 72)">
              <title>{`${item.label} ${item.value}건`}</title>
            </circle>
          )
        })}
        <text x="72" y="72" className="dashboard-total">{total.toLocaleString('ko-KR')}</text>
        <text x="72" y="90" className="dashboard-unit">전체</text>
      </svg>
      <ul>
        {items.map((item) => (
          <li key={item.label}>
            <i style={{ background: item.color }} aria-hidden="true" />
            <span>{item.label}</span>
            <strong>{item.value.toLocaleString('ko-KR')}건</strong>
            <small>{total ? Math.round((item.value / total) * 100) : 0}%</small>
          </li>
        ))}
      </ul>
    </div>
  )
}

// days: [{ date: 'yyyy-MM-dd', value }]
export function DailyBars({ days }) {
  const max = Math.max(1, ...days.map((d) => d.value))
  return (
    <ul className="dashboard-bars">
      {days.map((d) => (
        <li key={d.date} title={`${d.date} ${d.value}건`}>
          <strong>{d.value.toLocaleString('ko-KR')}</strong>
          <div><span style={{ height: `${(d.value / max) * 100}%` }} /></div>
          <small>{d.date.slice(5).replace('-', '.')}</small>
        </li>
      ))}
    </ul>
  )
}
