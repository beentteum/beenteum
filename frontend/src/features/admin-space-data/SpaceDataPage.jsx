import { useEffect, useState } from 'react'
import { Link } from 'react-router'
import { apiClient } from '../../shared/api/client'
import Pagination from '../admin/Pagination'
import useAuthError from '../admin/useAuthError'
import { CONGESTION_LABELS, errorMessage, formatTime } from '../admin-report/api'
import '../admin-report/adminReport.css'

const EMPTY = { q: '', region: '', level: '' }

function Level({ value }) {
  if (!value) return <span className="report-badge">정보 부족</span>
  return <span className={`report-badge ${value}`}>{CONGESTION_LABELS[value]}</span>
}

export default function SpaceDataPage() {
  const [form, setForm] = useState(EMPTY)
  const [query, setQuery] = useState({ ...EMPTY, page: 0, size: 10 })
  const [data, setData] = useState(null)
  const [error, setError] = useState('')
  const onAuthError = useAuthError()

  useEffect(() => {
    const controller = new AbortController()
    const params = Object.fromEntries(Object.entries(query).filter(([, v]) => v !== ''))
    apiClient.get('/api/admin/analysis/cafes', { params, signal: controller.signal })
      .then((response) => { setData(response.data.data); setError('') })
      .catch((e) => {
        if (controller.signal.aborted || onAuthError(e)) return
        setData(null)
        setError(errorMessage(e))
      })
    return () => controller.abort()
  }, [query, onAuthError])

  const field = (name) => ({ value: form[name], onChange: (e) => setForm({ ...form, [name]: e.target.value }) })
  const totalPages = data ? Math.max(1, Math.ceil(data.totalCount / query.size)) : 1

  return (
    <div className="report-page">
      <h1>공간 상태 데이터 관리</h1>
      <p className="report-lead">카페별 혼잡도 데이터의 수집 상태를 확인합니다.</p>

      <form className="report-card report-search admin-gap" onSubmit={(e) => { e.preventDefault(); setQuery({ ...form, page: 0, size: query.size }) }}>
        <label className="wide">카페명 또는 주소 검색<input {...field('q')} placeholder="검색어를 입력하세요" maxLength={200} /></label>
        <label>지역 선택
          <select {...field('region')}>
            <option value="">전체 지역</option>
            {data?.regions.map((region) => <option key={region} value={region}>{region}</option>)}
          </select>
        </label>
        <label>현재 혼잡도
          <select {...field('level')}>
            <option value="">전체</option>
            {Object.entries(CONGESTION_LABELS).map(([value, text]) => <option key={value} value={value}>{text}</option>)}
            <option value="NONE">정보 부족</option>
          </select>
        </label>
        <button type="submit" className="primary"><svg viewBox="0 0 24 24" aria-hidden="true"><path d="M10.5 17a6.5 6.5 0 1 0 0-13 6.5 6.5 0 0 0 0 13zm5-1.5L21 21" /></svg>조회</button>
      </form>

      {error && <p className="report-error" role="alert">{error}</p>}

      <section className="report-card report-list admin-gap">
        <header>
          <h2>카페별 데이터 현황 <small>전체 {data?.totalCount ?? 0}건</small></h2>
          {data && <span className="report-sub">{formatTime(data.at)} 기준</span>}
        </header>
        <div className="report-table">
          <table>
            <thead>
              <tr>{['카페명', '주소', '현재 혼잡도', '예상 혼잡도', '유효 제보 수', '최근 제보', '관리'].map((t) => <th key={t} scope="col">{t}</th>)}</tr>
            </thead>
            <tbody>
              {data?.items.map((cafe) => (
                <tr key={cafe.cafeId}>
                  <td>{cafe.name}</td>
                  <td>{cafe.address}</td>
                  <td><Level value={cafe.current} /></td>
                  <td><Level value={cafe.expected} /></td>
                  <td>{cafe.sampleCount.toLocaleString('ko-KR')}건</td>
                  <td>{cafe.lastReportedAt ? formatTime(cafe.lastReportedAt) : '-'}</td>
                  <td><Link to={`/admin/spaces/${cafe.cafeId}`}>공간 정보</Link></td>
                </tr>
              ))}
              {data?.items.length === 0 && <tr><td colSpan={7}>조건에 맞는 카페가 없어요.</td></tr>}
              {!data && !error && <tr><td colSpan={7}>불러오는 중…</td></tr>}
            </tbody>
          </table>
        </div>
        <Pagination page={query.page} totalPages={totalPages} onChange={(page) => setQuery({ ...query, page })}
          size={query.size} onSizeChange={(size) => setQuery({ ...query, size, page: 0 })} />
      </section>
    </div>
  )
}
