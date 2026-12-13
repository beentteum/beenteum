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

export const formatTime = (value) => new Date(value).toLocaleString('ko-KR', {
  timeZone: 'Asia/Seoul', dateStyle: 'medium', timeStyle: 'short',
})

export const partyLabel = (value) => {
  if (!value) return '미입력'
  return value === '4+' ? '4명 이상' : `${value}명`
}
