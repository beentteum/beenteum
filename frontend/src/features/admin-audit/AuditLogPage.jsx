import { useEffect, useRef, useState } from 'react'
import { apiClient } from '../../shared/api/client'
import Pagination from '../admin/Pagination'
import useAuthError from '../admin/useAuthError'
import { errorMessage, formatTime, STATUS_LABELS } from '../admin-report/api'
import '../admin-report/adminReport.css'
import { changes } from './diff'
import './audit.css'

const PAGE_SIZE = 10
const EMPTY = { type: '', cafeId: '', adminId: '', from: '', to: '', q: '', sort: '' }
const ACTION_LABELS = { CREATE: '등록', UPDATE: '수정', DEACTIVATE: '비활성화', STATUS_CHANGE: '상태 변경' }
const TYPE_LABELS = { CAFE: '카페 정보', CAFE_SPACE_INFO: '공간 정보', REPORT: '제보 상태' }
const FIELD_LABELS = {
  status: '처리 상태', reason: '사유', name: '카페명', address: '지번 주소', road_address: '도로명 주소',
  detail_address: '상세 주소', phone_number: '전화번호', registration_status: '등록 상태', location: '위치',
  lat: '위도', lng: '경도', sido: '시·도', sigungu: '시·군·구', seat_count: '좌석 수',
  outlet_type: '콘센트', wifi_type: '와이파이', business_hours: '영업시간', visit_purposes: '방문 목적', images: '이미지',
}
// 'cafe.name' 처럼 펼친 항목은 마지막 이름으로 표시한다
const label = (key) => FIELD_LABELS[key.split('.').pop()] ?? key

const text = (value) => {
  if (value === undefined || value === null || value === '') return '-'
  if (Array.isArray(value)) return value.some((v) => typeof v === 'object') ? `개` : value.join(', ') || '-'
  if (typeof value === 'object') return JSON.stringify(value)
  return STATUS_LABELS[value] ?? String(value)
}

// 표에는 앞의 3개만 보여준다
const summarize = (list, value) => (list.length > 3 ? [...list.slice(0, 3).map(value), `외 ${list.length - 3}건`] : list.map(value)).join(', ') || '-'

function relative(value) {
  if (!value) return '-'
  const minutes = Math.floor((Date.now() - new Date(value)) / 60000)
  if (minutes < 1) return '방금'
  if (minutes < 60) return `${minutes}분 전`
  if (minutes < 1440) return `${Math.floor(minutes / 60)}시간 전`
  return `${Math.floor(minutes / 1440)}일 전`
}

function ChangeDialog({ item, onClose }) {
  const ref = useRef(null)
  useEffect(() => { if (!ref.current.open) ref.current.showModal() }, [])
  const rows = changes(item.before, item.after)
  if (item.after?.reason) rows.push({ key: 'reason', after: item.after.reason })
  return (
    <dialog ref={ref} className="report-panel" onClose={onClose} aria-labelledby="audit-title">
      <header>
        <div>
          <small>변경 상세</small>
          <h2 id="audit-title">{item.targetCode}</h2>
        </div>
        <button type="button" className="report-close" onClick={() => ref.current.close()} aria-label="닫기">✕</button>
      </header>
      <section>
        <dl>
          <dt>대상</dt><dd>{item.targetName ?? '-'}</dd>
          <dt>관리자</dt><dd>{item.adminName}</dd>
          <dt>변경 일시</dt><dd>{formatTime(item.changedAt)}</dd>
          <dt>작업</dt><dd>{ACTION_LABELS[item.action] ?? item.action}</dd>
        </dl>
      </section>
      {rows.map((row) => (
        <section key={row.key}>
          <h3>{label(row.key)}</h3>
          <dl>
            <dt>변경 전</dt><dd>{text(row.before)}</dd>
            <dt>변경 후</dt><dd>{text(row.after)}</dd>
          </dl>
        </section>
      ))}
      <footer><button type="button" onClick={() => ref.current.close()}>닫기</button></footer>
    </dialog>
  )
}

export default function AuditLogPage() {
  const [form, setForm] = useState(EMPTY)
  const [query, setQuery] = useState({ ...EMPTY, page: 0, size: PAGE_SIZE })
  const [data, setData] = useState(null)
  const [error, setError] = useState('')
  const [selected, setSelected] = useState(null)
  const onAuthError = useAuthError()

  useEffect(() => {
    const controller = new AbortController()
    const params = Object.fromEntries(Object.entries(query).filter(([, v]) => v !== ''))
    apiClient.get('/api/admin/audit-logs', { params, signal: controller.signal })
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
  const summary = data?.summary
  const cards = [
    ['전체 변경', summary ? `${summary.total}건` : '-'],
    ['카페·공간 정보 변경', summary ? `${summary.cafeInfo}건` : '-'],
    ['제보 상태 변경', summary ? `${summary.report}건` : '-'],
    ['최근 변경', relative(summary?.lastChangedAt)],
  ]

  return (
    <div className="report-page">
      <h1>변경 이력</h1>
      <p className="report-lead">카페·공간 정보 및 제보 상태 변경 내역을 확인합니다.</p>

      <form className="report-card report-search audit-search admin-gap" onSubmit={(e) => { e.preventDefault(); setQuery({ ...form, page: 0, size: query.size }) }}>
        <label>변경 유형
          <select {...field('type')}>
            <option value="">전체</option>
            <option value="CAFE_INFO">카페·공간 정보</option>
            <option value="REPORT">제보 상태</option>
          </select>
        </label>
        <label>대상 카페
          <select {...field('cafeId')}>
            <option value="">전체 카페</option>
            {data?.cafes.map((o) => <option key={o.id} value={o.id}>{o.name}</option>)}
          </select>
        </label>
        <label>관리자
          <select {...field('adminId')}>
            <option value="">전체 관리자</option>
            {data?.admins.map((o) => <option key={o.id} value={o.id}>{o.name}</option>)}
          </select>
        </label>
        <div className="audit-period" role="group" aria-label="조회 기간">
          <span>조회 기간</span>
          <input type="date" aria-label="시작일" {...field('from')} />
          <span aria-hidden="true">~</span>
          <input type="date" aria-label="종료일" {...field('to')} />
        </div>
        <label className="audit-keyword">검색<input {...field('q')} placeholder="변경 항목 또는 대상 검색" maxLength={100} /></label>
        <button type="submit" className="primary"><svg viewBox="0 0 24 24" aria-hidden="true"><path d="M10.5 17a6.5 6.5 0 1 0 0-13 6.5 6.5 0 0 0 0 13zm5-1.5L21 21" /></svg>조회</button>
      </form>

      {error && <p className="report-error" role="alert">{error}</p>}

      <section aria-label="변경 현황" className="report-summary admin-gap">
        {cards.map(([label, value]) => (
          <div key={label} className="report-card report-stat"><div><span>{label}</span></div><strong>{value}</strong></div>
        ))}
      </section>

      <section className="report-card report-list audit-list admin-gap">
        <header>
          <h2>변경 이력 목록 <small>전체 {data?.totalCount ?? 0}건</small></h2>
          <div className="report-selects">
            <select aria-label="정렬" value={query.sort} onChange={(e) => { setForm({ ...form, sort: e.target.value }); setQuery({ ...query, sort: e.target.value, page: 0 }) }}>
              <option value="">최근 변경순</option>
              <option value="OLDEST">오래된 변경순</option>
            </select>
          </div>
        </header>
        <div className="report-table">
          <table>
            <thead>
              <tr>
                {['변경 일시', '관리자', '변경 대상', '변경 유형', '변경 항목', '변경 전', '변경 후', '상세'].map((title) => (
                  <th key={title} scope="col">{title}</th>
                ))}
              </tr>
            </thead>
            <tbody>
              {data?.items.map((item) => {
                const rows = changes(item.before, item.after)
                return (
                  <tr key={item.logId}>
                    <td>{formatTime(item.changedAt)}</td>
                    <td>{item.adminName}</td>
                    <td>{item.targetName ?? '-'}<div className="report-sub">{item.targetCode}</div></td>
                    <td><span className="audit-type">{TYPE_LABELS[item.targetType] ?? item.targetType}</span></td>
                    <td>{summarize(rows, (r) => label(r.key))}</td>
                    <td><span className="audit-value before">{summarize(rows, (r) => text(r.before))}</span></td>
                    <td><span className="audit-value">{summarize(rows, (r) => text(r.after))}</span></td>
                    <td><button type="button" className="audit-more" onClick={() => setSelected(item)}>상세보기</button></td>
                  </tr>
                )
              })}
              {data?.items.length === 0 && <tr><td colSpan={8}>변경 이력이 없어요.</td></tr>}
              {!data && !error && <tr><td colSpan={8}>불러오는 중…</td></tr>}
            </tbody>
          </table>
        </div>
        <Pagination page={query.page} totalPages={totalPages} onChange={(page) => setQuery({ ...query, page })}
          size={query.size} onSizeChange={(size) => setQuery({ ...query, size, page: 0 })} />
      </section>

      {selected && <ChangeDialog item={selected} onClose={() => setSelected(null)} />}
    </div>
  )
}
