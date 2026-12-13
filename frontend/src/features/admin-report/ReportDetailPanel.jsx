import { useEffect, useRef, useState } from 'react'
import {
  CONGESTION_LABELS, STATUS_LABELS, changeReportStatus, errorMessage, fetchReport, formatTime, partyLabel,
} from './api'

// <dialog>.showModal() 이 포커스 가두기와 Esc 닫기를 처리한다
export default function ReportDetailPanel({ reportId, onClose, onChanged, onAuthError }) {
  const ref = useRef(null)
  const [detail, setDetail] = useState(null)
  const [error, setError] = useState('')
  const [editing, setEditing] = useState(false)
  const [status, setStatus] = useState('')
  const [reason, setReason] = useState('')
  const [saving, setSaving] = useState(false)

  useEffect(() => {
    if (!ref.current.open) ref.current.showModal()
    const controller = new AbortController()
    fetchReport(reportId, controller.signal)
      .then(setDetail)
      .catch((e) => {
        if (controller.signal.aborted) return
        if (!onAuthError(e)) setError(errorMessage(e))
      })
    return () => controller.abort()
  }, [reportId, onAuthError])

  const save = async (event) => {
    event.preventDefault()
    setSaving(true)
    setError('')
    try {
      setDetail(await changeReportStatus(reportId, status, reason.trim()))
      setEditing(false)
      setReason('')
      onChanged()
    } catch (e) {
      if (!onAuthError(e)) setError(errorMessage(e))
    } finally {
      setSaving(false)
    }
  }

  const report = detail?.report

  return (
    <dialog ref={ref} className="report-panel" onClose={onClose} aria-labelledby="report-panel-title">
      <header>
        <div>
          <small>제보 상세</small>
          <h2 id="report-panel-title">{report?.reportCode ?? '불러오는 중…'}</h2>
        </div>
        <button type="button" onClick={() => ref.current.close()} aria-label="닫기">✕</button>
      </header>

      {error && <p className="report-error" role="alert">{error}</p>}

      {report && (
        <>
          <section>
            <h3>제보 기본 정보 <span className={`report-badge ${report.status}`}>{STATUS_LABELS[report.status]}</span></h3>
            <dl>
              <dt>카페명</dt><dd>{report.cafeName}</dd>
              <dt>제보 시각</dt><dd>{formatTime(report.reportedAt)}</dd>
              <dt>집계 반영 여부</dt><dd>{detail.aggregated ? '집계 반영' : '집계 제외'}</dd>
            </dl>
          </section>
          <section>
            <h3>사용자 입력 정보</h3>
            <dl>
              <dt>혼잡도</dt><dd>{CONGESTION_LABELS[report.congestion]}</dd>
              <dt>좌석 여유</dt><dd>{report.seatAvailability ?? '미입력'}</dd>
              <dt>소음</dt><dd>{report.noiseLevel ?? '미입력'}</dd>
              <dt>방문 인원</dt><dd>{partyLabel(report.partySize)}</dd>
            </dl>
            <p className="report-note">사용자가 입력한 값은 관리자가 수정할 수 없어요.</p>
          </section>
          <section>
            <h3>현장 인증 정보</h3>
            <dl>
              <dt>QR 인증</dt><dd>{detail.qrVerified ? '인증 완료' : '미인증'}</dd>
              <dt>위치 인증</dt><dd>{detail.locationVerified ? '인증 완료' : '미인증'}</dd>
              <dt>인증 시각</dt><dd>{formatTime(detail.authenticatedAt)}</dd>
            </dl>
          </section>

          {editing ? (
            <form onSubmit={save}>
              <label>
                변경할 상태
                <select value={status} onChange={(e) => setStatus(e.target.value)} required>
                  <option value="" disabled>선택</option>
                  {Object.entries(STATUS_LABELS).filter(([key]) => key !== report.status)
                    .map(([key, label]) => <option key={key} value={key}>{label}</option>)}
                </select>
              </label>
              <label>
                사유 (선택)
                <textarea value={reason} onChange={(e) => setReason(e.target.value)} maxLength={500} rows={3} />
              </label>
              <footer>
                <button type="button" onClick={() => setEditing(false)}>취소</button>
                <button type="submit" className="primary" disabled={saving || !status}>
                  {saving ? '저장 중…' : '저장'}
                </button>
              </footer>
            </form>
          ) : (
            <footer>
              <button type="button" onClick={() => ref.current.close()}>닫기</button>
              <button type="button" className="primary" onClick={() => { setStatus(''); setEditing(true) }}>
                상태 변경
              </button>
            </footer>
          )}
        </>
      )}
    </dialog>
  )
}
