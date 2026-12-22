import { useEffect, useState } from 'react'
import { Link } from 'react-router'
import { apiClient } from '../../shared/api/client'
import useAuthError from '../admin/useAuthError'
import { getAdminCafeSummary } from '../admin-cafe/services/adminCafeApi'
import { CONGESTION_LABELS, errorMessage, fetchReports, formatTime, STATUS_LABELS } from '../admin-report/api'
import '../admin-report/adminReport.css'
import { DailyBars, Donut } from './Charts'
import './dashboard.css'

// 오늘을 포함한 최근 7일 (KST, yyyy-MM-dd)
const lastDays = () => Array.from({ length: 7 }, (_, i) =>
  new Intl.DateTimeFormat('en-CA', { timeZone: 'Asia/Seoul' }).format(new Date(Date.now() - (6 - i) * 86400000)))
// 상태 색은 다른 관리자 화면과 같은 의미색
const GOOD = 'var(--success)', CAUTION = 'var(--crema)', BAD = 'var(--error)'
const count = (value) => (value === undefined ? '-' : `${value.toLocaleString('ko-KR')}건`)

export default function DashboardPage() {
  const [data, setData] = useState({})
  const [error, setError] = useState('')
  const onAuthError = useAuthError()

  useEffect(() => {
    const controller = new AbortController()
    const { signal } = controller
    // 한 곳이 실패해도 나머지 카드는 보여준다
    const load = (key, request) => request
      .then((value) => { if (!signal.aborted) setData((previous) => ({ ...previous, [key]: value })) })
      .catch((e) => { if (!signal.aborted && !onAuthError(e)) setError(errorMessage(e)) })

    load('cafes', getAdminCafeSummary())
    load('reports', fetchReports({ size: 5 }, signal))
    load('daily', Promise.all(lastDays().map((date) =>
      fetchReports({ from: date, to: date, size: 1 }, signal).then((r) => ({ date, value: r.summary.total })))))
    load('congestion', Promise.all(Object.keys(CONGESTION_LABELS).map((level) =>
      fetchReports({ congestion: level, size: 1 }, signal).then((r) => [level, r.totalCount]))).then(Object.fromEntries))
    load('audit', apiClient.get('/api/admin/audit-logs', { params: { size: 5 }, signal }).then((r) => r.data.data))
    return () => controller.abort()
  }, [onAuthError])

  const { cafes, reports, daily, congestion, audit } = data
  const cards = [
    ['전체 등록 카페', count(cafes?.totalCount), '/admin/spaces'],
    ['오늘 제보', count(daily?.at(-1).value), '/admin/reports'],
    ['검토 필요 제보', count(reports?.summary.pending), '/admin/reports'],
    ['정보 보완 필요 카페', count(cafes?.needsUpdateCount), '/admin/spaces'],
  ]

  return (
    <div className="report-page">
      <h1>대시보드</h1>
      <p className="report-lead">등록 카페와 제보, 최근 변경 현황을 한눈에 확인합니다.</p>

      {error && <p className="report-error" role="alert">{error}</p>}

      <section aria-label="운영 현황" className="report-summary admin-gap">
        {cards.map(([label, value, to]) => (
          <div key={label} className="report-card report-stat">
            <div><span>{label}</span><Link to={to} aria-label={`${label} 화면으로`}>→</Link></div>
            <strong>{value}</strong>
          </div>
        ))}
      </section>

      <div className="dashboard-charts admin-gap">
        <section className="report-card dashboard-wide">
          <h2>최근 7일 제보 수</h2>
          {daily ? <DailyBars days={daily} /> : <p className="report-lead">불러오는 중…</p>}
        </section>
        <section className="report-card">
          <h2>카페 정보 등록 상태</h2>
          {cafes ? <Donut items={[
            { label: '등록 완료', value: cafes.completedCount, color: GOOD },
            { label: '검토 중', value: cafes.pendingCount, color: CAUTION },
            { label: '정보 보완 필요', value: cafes.needsUpdateCount, color: BAD },
          ]} /> : <p className="report-lead">불러오는 중…</p>}
        </section>
        <section className="report-card">
          <h2>제보 처리 상태</h2>
          {reports ? <Donut items={[
            { label: STATUS_LABELS.VALID, value: reports.summary.valid, color: GOOD },
            { label: STATUS_LABELS.PENDING, value: reports.summary.pending, color: CAUTION },
            { label: STATUS_LABELS.EXCLUDED, value: reports.summary.excluded, color: BAD },
          ]} /> : <p className="report-lead">불러오는 중…</p>}
        </section>
        <section className="report-card">
          <h2>제보 혼잡도 분포</h2>
          {congestion ? <Donut items={[
            { label: CONGESTION_LABELS.LOW, value: congestion.LOW, color: GOOD },
            { label: CONGESTION_LABELS.NORMAL, value: congestion.NORMAL, color: CAUTION },
            { label: CONGESTION_LABELS.HIGH, value: congestion.HIGH, color: BAD },
          ]} /> : <p className="report-lead">불러오는 중…</p>}
        </section>
      </div>

      <section className="report-card report-list admin-gap">
        <header><h2>최근 제보</h2><Link to="/admin/reports">전체 보기</Link></header>
        <div className="report-table">
          <table>
            <thead><tr>{['제보 시각', '카페', '혼잡도', '처리 상태'].map((t) => <th key={t} scope="col">{t}</th>)}</tr></thead>
            <tbody>
              {reports?.items.map((item) => (
                <tr key={item.reportId}>
                  <td>{formatTime(item.reportedAt)}</td>
                  <td>{item.cafeName}</td>
                  <td><span className={`report-badge ${item.congestion}`}>{CONGESTION_LABELS[item.congestion]}</span></td>
                  <td><span className={`report-badge ${item.status}`}>{STATUS_LABELS[item.status]}</span></td>
                </tr>
              ))}
              {reports?.items.length === 0 && <tr><td colSpan={4}>제보가 없어요.</td></tr>}
            </tbody>
          </table>
        </div>
      </section>

      <section className="report-card report-list admin-gap">
        <header><h2>최근 변경 이력</h2><Link to="/admin/audit-logs">전체 보기</Link></header>
        <div className="report-table">
          <table>
            <thead><tr>{['변경 일시', '관리자', '변경 대상'].map((t) => <th key={t} scope="col">{t}</th>)}</tr></thead>
            <tbody>
              {audit?.items.map((item) => (
                <tr key={item.logId}>
                  <td>{formatTime(item.changedAt)}</td>
                  <td>{item.adminName}</td>
                  <td>{item.targetName ?? item.targetCode}</td>
                </tr>
              ))}
              {audit?.items.length === 0 && <tr><td colSpan={3}>변경 이력이 없어요.</td></tr>}
            </tbody>
          </table>
        </div>
      </section>
    </div>
  )
}
