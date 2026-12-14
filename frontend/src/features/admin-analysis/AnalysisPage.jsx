import { useEffect, useState } from 'react'
import { apiClient } from '../../shared/api/client'
import Pagination from '../admin/Pagination'
import useAuthError from '../admin/useAuthError'
import { CONGESTION_LABELS, errorMessage, formatTime } from '../admin-report/api'
import { HourlyChart, WeekdayPattern } from './Charts'
import '../admin-report/adminReport.css'
import './analysis.css'

const PAGE_SIZE = 10
const MIN_SAMPLES = 8
const BASE = '/api/admin/analysis/cafes'
const LEVEL_CHIPS = [['', '전체'], ['LOW', '여유'], ['NORMAL', '보통'], ['HIGH', '혼잡'], ['NONE', '정보 부족']]

const compact = (params) => Object.fromEntries(Object.entries(params).filter(([, v]) => v !== ''))
const badge = (level) => (level
  ? <span className={`report-badge ${level}`}>{CONGESTION_LABELS[level]}</span>
  : <span className="report-badge">정보 부족</span>)

function freshness(at, lastReportedAt) {
  if (!lastReportedAt) return '4주 내 제보 없음'
  const minutes = Math.max(0, Math.floor((new Date(at) - new Date(lastReportedAt)) / 60000))
  if (minutes < 60) return `${minutes}분 전`
  return minutes < 1440 ? `${Math.floor(minutes / 60)}시간 전` : `${Math.floor(minutes / 1440)}일 전`
}

const ICONS = {
  store: 'M4 10v10h16V10M3 10l2-6h14l2 6H3z',
  pin: 'M12 21s-7-6-7-11a7 7 0 0 1 14 0c0 5-7 11-7 11zm0-9a2 2 0 1 0 0-4 2 2 0 0 0 0 4z',
  calendar: 'M4 6h16v14H4zM4 10h16M8 3v4M16 3v4',
  clock: 'M12 21a9 9 0 1 0 0-18 9 9 0 0 0 0 18zm0-13v4l3 2',
  search: 'M10.5 17a6.5 6.5 0 1 0 0-13 6.5 6.5 0 0 0 0 13zm5-1.5L21 21',
}
const Icon = ({ name }) => (
  <svg className="analysis-icon" viewBox="0 0 24 24" aria-hidden="true"><path d={ICONS[name]} /></svg>
)

export default function AnalysisPage() {
  const [form, setForm] = useState({ region: '', cafeId: '', date: '', hour: '' })
  const [time, setTime] = useState({ date: '', hour: '' }) // 조회에 적용된 기준 시각
  const [cafeId, setCafeId] = useState('')
  const [list, setList] = useState({ q: '', region: '', level: '', page: 0, size: PAGE_SIZE })
  const [keyword, setKeyword] = useState('')
  const [data, setData] = useState(null)
  const [detail, setDetail] = useState(null)
  const [error, setError] = useState('')
  const onAuthError = useAuthError()

  useEffect(() => {
    const controller = new AbortController()
    apiClient.get(BASE, { params: compact({ ...time, ...list }), signal: controller.signal })
      .then((response) => {
        const next = response.data.data
        setData(next)
        setError('')
        // 처음에는 첫 번째 카페를 보여준다
        setCafeId((current) => current || (next.cafes[0]?.cafeId ?? ''))
      })
      .catch((e) => {
        if (controller.signal.aborted || onAuthError(e)) return
        setData(null)
        setError(errorMessage(e))
      })
    return () => controller.abort()
  }, [time, list, onAuthError])

  useEffect(() => {
    if (!cafeId) return undefined
    const controller = new AbortController()
    apiClient.get(`${BASE}/${cafeId}`, { params: compact(time), signal: controller.signal })
      .then((response) => setDetail(response.data.data))
      .catch((e) => {
        if (controller.signal.aborted || onAuthError(e)) return
        setDetail(null)
        setError(errorMessage(e))
      })
    return () => controller.abort()
  }, [cafeId, time, onAuthError])

  const options = data?.cafes ?? []
  const submit = (event) => {
    event.preventDefault()
    setTime({ date: form.date, hour: form.hour })
    const inRegion = options.filter((o) => !form.region || o.region === form.region)
    if (form.cafeId) setCafeId(form.cafeId)
    else if (inRegion.length && !inRegion.some((o) => o.cafeId === cafeId)) setCafeId(inRegion[0].cafeId)
    setList((current) => ({ ...current, region: form.region, page: 0 }))
  }
  const field = (name) => ({ value: form[name], onChange: (e) => setForm({ ...form, [name]: e.target.value }) })
  const select = (id) => {
    setCafeId(id)
    setForm((current) => ({ ...current, cafeId: id }))
    window.scrollTo({ top: 0, behavior: 'smooth' })
  }
  const cafe = detail?.cafe
  const secured = cafe && cafe.sampleCount >= MIN_SAMPLES
  const usable = cafe && (cafe.current || cafe.expected)
  const totalPages = data ? Math.max(1, Math.ceil(data.totalCount / list.size)) : 1
  const cards = [
    ['현재 혼잡도', cafe ? badge(cafe.current) : '-', '최근 60분 정상 반영 제보 기준'],
    ['예상 혼잡도', cafe ? badge(cafe.expected) : '-', '4주 같은 요일·시간대 8건 이상'],
    ['정보 최신성', cafe ? freshness(detail.at, cafe.lastReportedAt) : '-', '마지막 정상 반영 제보 기준'],
    ['데이터 확보 상태', cafe ? (secured ? '확보' : '부족') : '-', cafe ? `표본 ${cafe.sampleCount} / ${MIN_SAMPLES}건` : ''],
  ]
  const diagnosis = [
    ['최근 갱신 시각', cafe?.lastReportedAt ? formatTime(cafe.lastReportedAt) : '-'],
    ['데이터 확보 여부', cafe ? (secured ? '확보' : '미확보') : '-'],
    ['데이터 누락 여부', cafe ? (cafe.lastReportedAt ? '제보 있음' : '4주 내 제보 없음') : '-'],
    ['분석 가능 여부', cafe ? (usable ? '가능' : '불가') : '-'],
    ['정보 부족 여부', cafe ? (usable ? '아니오' : '정보 부족') : '-'],
  ]

  return (
    <div className="report-page analysis-page">
      <h1>공간 상태 분석 / 혼잡도 관리</h1>
      <p className="report-lead">공간별 혼잡도와 데이터 상태를 조회하고, 시간대별 혼잡 패턴 및 수집 품질을 분석합니다.</p>

      <form className="report-card report-search analysis-filter admin-gap" onSubmit={submit}>
        <label><span><Icon name="store" />공간 선택</span>
          <select {...field('cafeId')}>
            <option value="">선택</option>
            {options.filter((o) => !form.region || o.region === form.region)
              .map((o) => <option key={o.cafeId} value={o.cafeId}>{o.name}</option>)}
          </select>
        </label>
        <label><span><Icon name="pin" />지역 선택</span>
          <select value={form.region} onChange={(e) => setForm({ ...form, region: e.target.value, cafeId: '' })}>
            <option value="">전체 지역</option>
            {data?.regions?.map((region) => <option key={region} value={region}>{region}</option>)}
          </select>
        </label>
        <label><span><Icon name="calendar" />조회일자</span><input type="date" {...field('date')} /></label>
        <label><span><Icon name="clock" />기준 시각</span>
          <select {...field('hour')}>
            <option value="">현재</option>
            {Array.from({ length: 24 }, (_, h) => <option key={h} value={h}>{String(h).padStart(2, '0')}:00</option>)}
          </select>
        </label>
        <button type="submit" className="primary"><Icon name="search" />조회</button>
      </form>

      {error && <p className="report-error" role="alert">{error}</p>}

      <h2>{cafe ? cafe.name : '카페를 선택해 주세요'}</h2>
      <p className="report-sub">{detail ? `${formatTime(detail.at)} 기준` : ''}</p>
      <section aria-label="선택한 공간 현황" className="report-summary admin-gap">
        {cards.map(([label, value, note]) => (
          <div key={label} className="report-card report-stat">
            <div><span>{label}</span></div>
            <strong>{value}</strong>
            <p>{note}</p>
          </div>
        ))}
      </section>

      <section className="report-card">
        <header className="analysis-title">
          <h2>시간대별 혼잡도 변화</h2>
          <ul className="analysis-legend">
            <li><i className="solid" />현재 혼잡도</li>
            <li><i className="dashed" />예상 혼잡도</li>
            <li><i className="box" />정보 부족 구간</li>
          </ul>
        </header>
        {detail ? <HourlyChart hourly={detail.hourly} current={Number(new Intl.DateTimeFormat('en-GB', { hour: '2-digit', hourCycle: 'h23', timeZone: 'Asia/Seoul' }).format(new Date(detail.at)))} /> : <p className="report-sub">표시할 데이터가 없어요.</p>}
      </section>

      <div className="analysis-two">
        <section className="report-card">
          <h2>요일별 누적 혼잡 패턴</h2>
          <p className="report-sub">최근 4주 정상 반영 제보에서 가장 많은 상태</p>
          {detail ? <WeekdayPattern weekdays={detail.weekdays} /> : <p className="report-sub">표시할 데이터가 없어요.</p>}
        </section>
        <section className="report-card">
          <h2>데이터 상태 및 신뢰성 진단</h2>
          <dl className="analysis-diagnosis">
            {diagnosis.map(([label, value]) => <div key={label}><dt>{label}</dt><dd>{value}</dd></div>)}
          </dl>
        </section>
      </div>

      <section className="report-card report-list">
        <header>
          <h2>전체 공간 상태 조회 <small>({data?.cafes.length ?? 0}개소 등록)</small></h2>
        </header>
        <form className="analysis-tools" onSubmit={(e) => { e.preventDefault(); setList({ ...list, q: keyword, page: 0 }) }}>
          {/* 버튼 없이 Enter 로 검색한다 */}
          <div className="analysis-search">
            <svg viewBox="0 0 24 24" width="18" height="18" aria-hidden="true"><circle cx="10.5" cy="10.5" r="6.5" /><path d="M15.5 15.5 21 21" /></svg>
            <input type="search" value={keyword} onChange={(e) => setKeyword(e.target.value)} placeholder="카페명 검색..." aria-label="카페명 검색" maxLength={200} />
          </div>
          <div className="report-chips" role="group" aria-label="현재 혼잡도">
            {LEVEL_CHIPS.map(([key, label]) => (
              <button key={key} type="button" aria-pressed={list.level === key} onClick={() => setList({ ...list, level: key, page: 0 })}>{label}</button>
            ))}
          </div>
          {/* 정렬 기준은 지금 최근 갱신순 하나뿐이다 */}
          <select className="analysis-sort" aria-label="정렬" defaultValue="recent">
            <option value="recent">최근 갱신순</option>
          </select>
        </form>
        <div className="report-table analysis-table">
          <table>
            <colgroup>
              {/* 첫 열 337px: 현재 혼잡도 열이 위 '여유' 칩의 왼쪽에 맞는 너비. 검색칸(240px)이나 칩 여백을 바꾸면 같이 바꾼다 */}
              <col style={{ width: 337 }} />
              {[1, 2, 3, 4, 5, 6].map((i) => <col key={i} />)}
            </colgroup>
            <thead>
              <tr>
                {['공간 정보', '현재 혼잡도', '예상 혼잡도', '정보 최신성', '데이터 확보 상태', '최근 갱신', '상세'].map((title) => (
                  <th key={title} scope="col">{title}</th>
                ))}
              </tr>
            </thead>
            <tbody>
              {data?.items.map((item) => (
                <tr key={item.cafeId}>
                  <td><strong>{item.name}</strong><div className="report-sub">{item.address}</div></td>
                  <td>{badge(item.current)}</td>
                  <td>{badge(item.expected)}</td>
                  <td>{freshness(data.at, item.lastReportedAt)}</td>
                  <td>{item.sampleCount >= MIN_SAMPLES ? '확보' : `부족 (${item.sampleCount}건)`}</td>
                  <td>{item.lastReportedAt ? formatTime(item.lastReportedAt) : '-'}</td>
                  <td><button type="button" onClick={() => select(item.cafeId)}>상세보기</button></td>
                </tr>
              ))}
              {data?.items.length === 0 && <tr><td colSpan={7}>조건에 맞는 공간이 없어요.</td></tr>}
              {!data && !error && <tr><td colSpan={7}>불러오는 중…</td></tr>}
            </tbody>
          </table>
        </div>
        <Pagination page={list.page} totalPages={totalPages} onChange={(page) => setList({ ...list, page })}
          size={list.size} onSizeChange={(size) => setList({ ...list, size, page: 0 })} />
      </section>
    </div>
  )
}
