import { getStoredAuthSession } from '../../shared/api/tokenStorage'
import '../admin-report/adminReport.css'

// 서버에 저장하는 설정은 아직 없다. 값은 CongestionCalculator 의 정책과 같게 유지한다
const RULES = [
  ['현재 혼잡도', '최근 60분의 정상 반영 제보를 사용합니다.'],
  ['시간 가중치', '0~15분 1.5배, 15~30분 1.0배, 30~60분 0.5배'],
  ['예상 혼잡도', '최근 4주 같은 요일·시간대 제보가 8건 이상일 때 표시합니다.'],
  ['집계 제외', '검토 필요·집계 제외 상태의 제보는 계산에 넣지 않습니다.'],
]

export default function SettingsPage() {
  const user = getStoredAuthSession()?.user
  const account = [
    ['닉네임', user?.nickname ?? '시스템 관리자'],
    ['이메일', user?.email ?? '-'],
    ['권한', '관리자'],
  ]

  return (
    <div className="report-page">
      <h1>설정</h1>
      <p className="report-lead">계정 정보와 혼잡도 집계 기준을 확인합니다.</p>

      {[['내 계정', account], ['혼잡도 집계 기준', RULES]].map(([title, rows]) => (
        <section key={title} className="report-card report-list admin-gap">
          <header><h2>{title}</h2></header>
          <div className="report-table">
            <table>
              <tbody>
                {rows.map(([label, value]) => <tr key={label}><th scope="row">{label}</th><td>{value}</td></tr>)}
              </tbody>
            </table>
          </div>
        </section>
      ))}
    </div>
  )
}
