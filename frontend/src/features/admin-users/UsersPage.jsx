import { useEffect, useState } from 'react'
import { apiClient } from '../../shared/api/client'
import Pagination from '../admin/Pagination'
import useAuthError from '../admin/useAuthError'
import { errorMessage, formatTime } from '../admin-report/api'
import '../admin-report/adminReport.css'

const EMPTY = { q: '', role: '' }
const ROLE_LABELS = { USER: '일반 사용자', ADMIN: '관리자' }

export default function UsersPage() {
  const [form, setForm] = useState(EMPTY)
  const [query, setQuery] = useState({ ...EMPTY, page: 0, size: 10 })
  const [data, setData] = useState(null)
  const [error, setError] = useState('')
  const onAuthError = useAuthError()

  useEffect(() => {
    const controller = new AbortController()
    const params = Object.fromEntries(Object.entries(query).filter(([, v]) => v !== ''))
    apiClient.get('/api/admin/users', { params, signal: controller.signal })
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
    ['전체 계정', summary?.total], ['일반 사용자', summary?.users],
    ['관리자', summary?.admins], ['최근 7일 가입', summary?.joinedThisWeek],
  ]

  return (
    <div className="report-page">
      <h1>사용자 관리</h1>
      <p className="report-lead">가입한 계정과 제보 활동을 확인합니다. 조회 전용입니다.</p>

      <section aria-label="계정 현황" className="report-summary admin-gap">
        {cards.map(([label, value]) => (
          <div key={label} className="report-card report-stat"><div><span>{label}</span></div><strong>{value ?? '-'}<small>{value === undefined ? '' : '명'}</small></strong></div>
        ))}
      </section>

      <form className="report-card report-search admin-gap" onSubmit={(e) => { e.preventDefault(); setQuery({ ...form, page: 0, size: query.size }) }}>
        <label className="wide">닉네임 또는 이메일 검색<input {...field('q')} placeholder="검색어를 입력하세요" maxLength={100} /></label>
        <label>권한
          <select {...field('role')}>
            <option value="">전체</option>
            {Object.entries(ROLE_LABELS).map(([value, text]) => <option key={value} value={value}>{text}</option>)}
          </select>
        </label>
        <button type="submit" className="primary"><svg viewBox="0 0 24 24" aria-hidden="true"><path d="M10.5 17a6.5 6.5 0 1 0 0-13 6.5 6.5 0 0 0 0 13zm5-1.5L21 21" /></svg>조회</button>
      </form>

      {error && <p className="report-error" role="alert">{error}</p>}

      <section className="report-card report-list admin-gap">
        <header><h2>사용자 목록 <small>전체 {data?.totalCount ?? 0}명</small></h2></header>
        <div className="report-table">
          <table>
            <thead>
              <tr>{['닉네임', '이메일', '권한', '계정 상태', '제보 수', '가입일'].map((t) => <th key={t} scope="col">{t}</th>)}</tr>
            </thead>
            <tbody>
              {data?.items.map((user) => (
                <tr key={user.userId}>
                  <td>{user.nickname ?? '-'}</td>
                  <td>{user.email}</td>
                  <td>{ROLE_LABELS[user.role] ?? user.role}</td>
                  <td><span className={`report-badge ${user.status === 'ACTIVE' ? 'VALID' : ''}`}>{user.status === 'ACTIVE' ? '정상' : '이용 중지'}</span></td>
                  <td>{user.reportCount.toLocaleString('ko-KR')}건</td>
                  <td>{formatTime(user.createdAt)}</td>
                </tr>
              ))}
              {data?.items.length === 0 && <tr><td colSpan={6}>조건에 맞는 사용자가 없어요.</td></tr>}
              {!data && !error && <tr><td colSpan={6}>불러오는 중…</td></tr>}
            </tbody>
          </table>
        </div>
        <Pagination page={query.page} totalPages={totalPages} onChange={(page) => setQuery({ ...query, page })}
          size={query.size} onSizeChange={(size) => setQuery({ ...query, size, page: 0 })} />
      </section>
    </div>
  )
}
