import { apiClient } from '../../shared/api/client'

const BASE = '/api/admin/reports'

export const STATUS_LABELS = { VALID: '정상 반영', PENDING: '검토 필요', EXCLUDED: '집계 제외' }
export const CONGESTION_LABELS = { LOW: '여유', NORMAL: '보통', HIGH: '혼잡' }

export async function fetchReports(filters, signal) {
  // 빈 값은 보내지 않는다
  const params = Object.fromEntries(Object.entries(filters).filter(([, value]) => value !== ''))
  const response = await apiClient.get(BASE, { params, signal })
  return response.data.data
}

export async function fetchReport(reportId, signal) {
  const response = await apiClient.get(`${BASE}/${reportId}`, { signal })
  return response.data.data
}

export async function changeReportStatus(reportId, status, reason) {
  const response = await apiClient.patch(`${BASE}/${reportId}/status`, { status, reason: reason || undefined })
  return response.data.data
}

export function errorMessage(error) {
  if (!error.response) return '서버에 연결할 수 없습니다.'
  return error.response.data?.detail || '요청을 처리하지 못했습니다.'
}

// 화면 표기: 2026.10.19 14:32 (KST)
export const formatTime = (value) => {
  const parts = Object.fromEntries(new Intl.DateTimeFormat('en-CA', {
    timeZone: 'Asia/Seoul', year: 'numeric', month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit', hourCycle: 'h23',
  }).formatToParts(new Date(value)).map((part) => [part.type, part.value]))
  return `${parts.year}.${parts.month}.${parts.day} ${parts.hour}:${parts.minute}`
}

export const partyLabel = (value) => {
  if (!value) return '미입력'
  return value === '4+' ? '4명 이상' : `${value}명`
}
