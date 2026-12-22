import { useEffect, useState } from 'react'
import Pagination from '../admin/Pagination'
import useAuthError from '../admin/useAuthError'
import {
  CONGESTION_LABELS, STATUS_LABELS, errorMessage, fetchReports, formatTime, partyLabel,
} from './api'
import ReportDetailPanel from './ReportDetailPanel'
import './adminReport.css'

const PAGE_SIZE = 10
const EMPTY = { cafeName: '', reportId: '', from: '', to: '', status: '', congestion: '', sort: '' }
const SUMMARY_CARDS = [
  { key: 'total', label: '전체 제보', note: '선택한 기간에 등록된 제보' },
  { key: 'valid', label: '정상 반영 제보', note: '집계 반영 대상 제보', status: 'VALID' },
  { key: 'pending', label: '검토 필요 제보', note: '확인이 필요한 제보', status: 'PENDING' },
  { key: 'excluded', label: '집계 제외 제보', note: '모든 집계에서 제외된 제보', status: 'EXCLUDED' },
]

function Chips({ legend, labels, value, onSelect }) {
  return (
    <div className="report-chips" role="group" aria-label={legend}>
      <span>{legend}</span>
      {[['', '전체'], ...Object.entries(labels)].map(([key, label]) => (
        <button key={key} type="button" aria-pressed={value === key} onClick={() => onSelect(key)}>{label}</button>
      ))}
    </div>
  )
}

export default function ReportsPage() {
  const [form, setForm] = useState(EMPTY) // 입력 중인 값
  const [query, setQuery] = useState({ ...EMPTY, page: 0 }) // 조회에 적용된 값
  const [data, setData] = useState(null)
  const [error, setError] = useState('')
  const [selected, setSelected] = useState(null)

  const onAuthError = useAuthError()

  useEffect(() => {
    const controller = new AbortController() // 늦게 온 이전 응답이 화면을 덮지 않게 취소
    fetchReports({ ...query, size: PAGE_SIZE }, controller.signal)
      .then((result) => { setData(result); setError('') })
      .catch((e) => {
        if (controller.signal.aborted || onAuthError(e)) return
        setData(null)
        setError(errorMessage(e))
      })
    return () => controller.abort()
  }, [query, onAuthError])

  const apply = (next) => {
    setForm(next)
    setQuery({ ...next, page: 0 })
  }
  const field = (name) => ({ value: form[name], onChange: (e) => setForm({ ...form, [name]: e.target.value }) })
  const totalPages = data ? Math.max(1, Math.ceil(data.totalCount / PAGE_SIZE)) : 1
  const period = query.from || query.to
    ? `${query.from.replaceAll('-', '.') || '처음'}–${query.to.replaceAll('-', '.') || '오늘'} 조회 기간 기준`
    : '전체 기간 기준'

  return (
    <div className="report-page">
      <h1>제보 관리</h1>
      <p className="report-lead">등록된 사용자 제보를 확인하고 검토 및 집계 반영 상태를 관리할 수 있어요.</p>

      <h2>제보 현황</h2>
      <p className="report-sub">{period}</p>
      <section aria-label="제보 현황" className="report-summary">
        {SUMMARY_CARDS.map(({ key, label, note, status }) => (
          <div key={key} className="report-card report-stat">
            <div>
              <span>{label}</span>
              {status && <span className={`report-badge dot ${status}`}>{STATUS_LABELS[status]}</span>}
            </div>
            <strong>{data ? data.summary[key] : '-'}<small> 건</small></strong>
            <p>{note}</p>
          </div>
        ))}
      </section>

      <h2>검색 및 필터</h2>
      <p className="report-sub">카페와 제보 조건을 선택해 필요한 내역을 빠르게 확인하세요.</p>
      <form className="report-card report-search" onSubmit={(e) => { e.preventDefault(); apply(form) }}>
        <label className="wide">카페명<input {...field('cafeName')} placeholder="카페명을 입력하세요" maxLength={200} /></label>
        <label>제보 ID<input {...field('reportId')} placeholder="제보 ID를 입력하세요" maxLength={40} /></label>
        <label>시작일<input type="date" {...field('from')} /></label>
        <label>종료일<input type="date" {...field('to')} /></label>
        <button type="submit" className="primary"><svg viewBox="0 0 24 24" aria-hidden="true"><path d="M10.5 17a6.5 6.5 0 1 0 0-13 6.5 6.5 0 0 0 0 13zm5-1.5L21 21" /></svg>조회</button>
        <div className="report-filters">
          <Chips legend="처리 상태" labels={STATUS_LABELS} value={form.status}
            onSelect={(status) => apply({ ...form, status })} />
          <Chips legend="혼잡도" labels={CONGESTION_LABELS} value={form.congestion}
            onSelect={(congestion) => apply({ ...form, congestion })} />
          <button type="button" className="report-reset" onClick={() => apply(EMPTY)}>검색 조건 초기화</button>
        </div>
      </form>

      {error && <p className="report-error" role="alert">{error}</p>}

      <section className="report-card report-list">
        <header>
          <div>
            <h2>사용자 제보 내역</h2>
            <p className="report-sub">검색 조건에 해당하는 제보를 확인하고 필요한 제보를 검토할 수 있어요. · 총 {data?.totalCount ?? 0}건</p>
          </div>
          <div className="report-selects">
            <select aria-label="목록 보기" value={query.status} onChange={(e) => apply({ ...form, status: e.target.value })}>
              <option value="">기본 목록</option>
              <option value="VALID">정상 반영 목록</option>
              <option value="PENDING">검토 필요 목록</option>
              <option value="EXCLUDED">집계 제외 목록</option>
            </select>
            <select aria-label="정렬" value={query.sort} onChange={(e) => apply({ ...form, sort: e.target.value })}>
              <option value="">최신 제보순</option>
              <option value="OLDEST">오래된 제보순</option>
            </select>
          </div>
        </header>
        <div className="report-table">
          <table>
            <thead>
              <tr>
                {['제보 ID', '카페명', query.sort === 'OLDEST' ? '제보 일시 ↑' : '제보 일시 ↓', '제보 혼잡도', '좌석 여유', '소음', '방문 인원', '처리 상태', ''].map((title, i) => (
                  <th key={i} scope="col">{title}</th>
                ))}
              </tr>
            </thead>
            <tbody>
              {data?.items.map((item) => (
                <tr key={item.reportId}>
                  <td className="report-code">{item.reportCode}</td>
                  <td>{item.cafeName}</td>
                  <td>{formatTime(item.reportedAt)}</td>
                  <td><span className={`report-badge ${item.congestion}`}>{CONGESTION_LABELS[item.congestion]}</span></td>
                  <td>{item.seatAvailability ?? '미입력'}</td>
                  <td>{item.noiseLevel ?? '미입력'}</td>
                  <td>{partyLabel(item.partySize)}</td>
                  <td><span className={`report-badge dot ${item.status}`}>{STATUS_LABELS[item.status]}</span></td>
                  <td><button type="button" className="report-link" onClick={() => setSelected(item.reportId)}>상세보기</button></td>
                </tr>
              ))}
              {data?.items.length === 0 && <tr><td colSpan={9}>조건에 맞는 제보가 없어요.</td></tr>}
              {!data && !error && <tr><td colSpan={9}>불러오는 중…</td></tr>}
            </tbody>
          </table>
        </div>
        <Pagination page={query.page} totalPages={totalPages} onChange={(page) => setQuery({ ...query, page })} />
      </section>

      <p className="report-rule">
        <strong>집계 반영 기준</strong>
        최근 60분 이내 정상 반영 제보만 현재 혼잡도 계산에 사용돼요. 검토 필요 및 집계 제외 제보는 혼잡도 집계에서 제외됩니다.
      </p>

      {selected && (
        <ReportDetailPanel reportId={selected} onClose={() => setSelected(null)}
          onChanged={() => setQuery((current) => ({ ...current }))} onAuthError={onAuthError} />
      )}
    </div>
  )
}
