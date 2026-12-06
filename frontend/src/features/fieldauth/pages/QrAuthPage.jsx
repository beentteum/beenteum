import { useCallback, useEffect, useRef, useState } from 'react'
import { Link, useNavigate, useSearchParams } from 'react-router'
import { getAccessToken } from '../../../shared/api/tokenStorage'
import FieldAuthModal from '../components/FieldAuthModal'
import QrScanner from '../components/QrScanner'
import {
  authenticateFieldVisit,
  fieldAuthMockMode,
  FieldAuthErrorType,
  getCurrentFieldAuth,
} from '../services/fieldAuthApi'
import { getCurrentLocation } from '../utils/location'
import { extractQrToken } from '../utils/qrToken'
import { formatSeconds, useCountdown } from '../useCountdown'
import '../styles/fieldAuth.css'

/**
 * QR 현장 인증 화면.
 *   /qr-auth?cafeId=10           카페 상세에서 진입 (앱 안에서 스캔)
 *   /qr-auth?token=<qrToken>     휴대폰 기본 카메라로 QR 을 찍어 진입 → 바로 인증 시작
 */
export default function QrAuthPage() {
  const navigate = useNavigate()
  const [searchParams] = useSearchParams()
  const cafeId = searchParams.get('cafeId')
  const initialToken = searchParams.get('token')
  const needsLogin = !fieldAuthMockMode && !getAccessToken()

  const [manualCode, setManualCode] = useState('')
  const [verifying, setVerifying] = useState(false)
  const [result, setResult] = useState(null)
  const [failure, setFailure] = useState(
    needsLogin ? { type: FieldAuthErrorType.LOGIN_REQUIRED, message: '로그인 후 현장 인증을 할 수 있어요.' } : null,
  )
  const busyRef = useRef(false)
  const lastTokenRef = useRef(null)

  const remaining = useCountdown(result?.localExpiresAt)
  const expired = Boolean(result) && remaining === 0

  const applyResult = useCallback((data, alreadyVerified = false) => {
    setResult({
      ...data,
      alreadyVerified,
      localExpiresAt: Date.now() + Number(data.remainingSeconds ?? 0) * 1000,
    })
  }, [])

  const verify = useCallback(async (rawValue) => {
    if (busyRef.current) return
    const qrToken = extractQrToken(rawValue)
    if (!qrToken) {
      setFailure({ type: FieldAuthErrorType.INVALID_QR, message: 'QR 코드에서 인증 정보를 찾지 못했어요.' })
      return
    }
    if (needsLogin) {
      setFailure({ type: FieldAuthErrorType.LOGIN_REQUIRED, message: '로그인 후 현장 인증을 할 수 있어요.' })
      return
    }

    busyRef.current = true
    lastTokenRef.current = qrToken
    setFailure(null)
    setVerifying(true)
    try {
      const location = await getCurrentLocation()
      const data = await authenticateFieldVisit({
        qrToken,
        latitude: location.latitude,
        longitude: location.longitude,
      }, cafeId)
      applyResult(data)
    } catch (error) {
      setFailure({ type: error?.type ?? FieldAuthErrorType.UNKNOWN, message: error?.message })
    } finally {
      busyRef.current = false
      setVerifying(false)
    }
  }, [applyResult, cafeId, needsLogin])

  // 기본 카메라로 QR 을 찍고 들어온 경우 바로 인증 시작
  useEffect(() => {
    if (!initialToken) return undefined
    // effect 안에서 바로 setState 하지 않도록 다음 tick 에 실행 (StrictMode 이중 실행 시 cleanup 으로 1번만 실행)
    const timer = setTimeout(() => verify(initialToken), 0)
    return () => clearTimeout(timer)
  }, [initialToken, verify])

  // 이미 15분 안에 인증한 카페면 인증 완료 상태로 보여준다
  useEffect(() => {
    if (initialToken || needsLogin || !cafeId) return undefined
    let ignore = false
    getCurrentFieldAuth(cafeId)
      .then((current) => {
        if (!ignore && current) {
          const remainingSeconds = current.remainingSeconds
            ?? Math.max(0, Math.floor((new Date(current.expiresAt).getTime() - Date.now()) / 1000))
          applyResult({ ...current, remainingSeconds }, true)
        }
      })
      .catch(() => {})
    return () => {
      ignore = true
    }
  }, [applyResult, cafeId, initialToken, needsLogin])

  const handleManualSubmit = (event) => {
    event.preventDefault()
    verify(manualCode)
  }

  const goBack = () => {
    if (cafeId) navigate(`/cafes/${cafeId}`)
    else navigate(-1)
  }

  const resetToScan = () => {
    setFailure(null)
    setResult(null)
  }

  const retry = () => {
    if (lastTokenRef.current) verify(lastTokenRef.current)
    else setFailure(null)
  }

  const scannerPaused = verifying || Boolean(result) || Boolean(failure)

  return (
    <div className="qr-page">
      <header className="qr-header">
        <button type="button" className="qr-header__back" onClick={goBack} aria-label="뒤로 가기">‹</button>
        <h1>QR 현장 인증</h1>
        <span aria-hidden="true" />
      </header>

      <main className="qr-main">
        <section className="qr-intro">
          <p className="qr-intro__title">카페 테이블이나 카운터의 QR 코드를 스캔해 주세요</p>
          <ul className="qr-intro__rules">
            <li><strong>반경 100m</strong> 안에서만 인증돼요</li>
            <li>인증 후 <strong>15분</strong> 동안 혼잡도를 제보할 수 있어요</li>
            <li>같은 카페는 <strong>60분</strong>에 한 번 제보할 수 있어요</li>
          </ul>
        </section>

        <QrScanner onDetect={verify} paused={scannerPaused} />

        <form className="qr-manual" onSubmit={handleManualSubmit}>
          <label htmlFor="qr-manual-code">QR 아래 코드를 직접 입력</label>
          <div className="qr-manual__row">
            <input
              id="qr-manual-code"
              value={manualCode}
              onChange={(event) => setManualCode(event.target.value)}
              placeholder="예: BT-1234-ABCD"
              autoComplete="off"
              autoCapitalize="characters"
            />
            <button type="submit" className="qr-button qr-button--primary" disabled={!manualCode.trim() || verifying}>
              인증
            </button>
          </div>
        </form>

        {fieldAuthMockMode && (
          <p className="qr-mock-hint">
            개발 Mock 모드 · 테스트 코드: <code>MOCK-INVALID</code>, <code>MOCK-FAR</code>, <code>MOCK-COOLDOWN</code>, 그 외 입력은 성공
          </p>
        )}

        <p className="qr-privacy">위치 정보는 인증에만 사용하고 저장하지 않아요.</p>
      </main>

      <FieldAuthModal open={verifying} tone="loading" title="현장 인증 중이에요">
        <p>현재 위치와 QR 코드를 확인하고 있어요.</p>
      </FieldAuthModal>

      {result && (
        <FieldAuthModal
          open
          tone={expired ? 'warning' : 'success'}
          title={expired ? '인증 시간이 만료되었어요' : `${result.cafeName ?? '카페'} 현장 인증 완료`}
          onClose={resetToScan}
          actions={expired
            ? [{ label: '다시 인증하기', primary: true, onClick: resetToScan }]
            : [
                { label: '혼잡도 제보하기', primary: true, onClick: () => navigate(`/cafes/${result.cafeId}/report`) },
                { label: '닫기', onClick: () => navigate(`/cafes/${result.cafeId}`) },
              ]}
        >
          {expired ? (
            <p>인증 후 15분이 지나 제보할 수 없어요. QR 코드를 다시 스캔해 주세요.</p>
          ) : (
            <>
              <p>{result.alreadyVerified ? '이미 인증된 카페예요.' : '지금 이 카페의 혼잡도를 알려 주세요.'}</p>
              <p className="qr-timer" aria-live="polite">
                남은 제보 시간 <strong>{formatSeconds(remaining)}</strong>
              </p>
              {typeof result.distanceMeters === 'number' && (
                <p className="qr-modal__sub">카페까지 약 {result.distanceMeters}m</p>
              )}
            </>
          )}
        </FieldAuthModal>
      )}

      {failure && <FailureModal failure={failure} onRetry={retry} onRescan={resetToScan} onBack={goBack} />}
    </div>
  )
}

function FailureModal({ failure, onRetry, onRescan, onBack }) {
  const { type, message } = failure

  if (type === FieldAuthErrorType.LOGIN_REQUIRED) {
    return (
      <FieldAuthModal
        open
        tone="warning"
        title="로그인이 필요해요"
        onClose={onBack}
        actions={[
          { label: '로그인하기', primary: true, onClick: () => { window.location.href = '/login' } },
          { label: '닫기', onClick: onBack },
        ]}
      >
        <p>{message || '현장 인증과 혼잡도 제보는 회원만 할 수 있어요.'}</p>
      </FieldAuthModal>
    )
  }

  if (type === FieldAuthErrorType.INVALID_QR) {
    return (
      <FieldAuthModal open tone="error" title="QR 코드를 확인해 주세요" onClose={onRescan}
        actions={[{ label: '다시 스캔하기', primary: true, onClick: onRescan }]}>
        <p>{message || '유효하지 않은 QR 코드예요.'}</p>
        <p className="qr-modal__sub">빈틈 제휴 카페에 비치된 QR 코드만 인증할 수 있어요.</p>
      </FieldAuthModal>
    )
  }

  if (type === FieldAuthErrorType.OUT_OF_RANGE) {
    return (
      <FieldAuthModal open tone="warning" title="카페 근처에서 인증해 주세요" onClose={onRescan}
        actions={[
          { label: '다시 시도', primary: true, onClick: onRetry },
          { label: '닫기', onClick: onRescan },
        ]}>
        <p>{message || '카페 반경 100m 안에서만 인증할 수 있어요.'}</p>
        <p className="qr-modal__sub">실내에서는 위치가 부정확할 수 있어요. 창가 쪽에서 다시 시도해 보세요.</p>
      </FieldAuthModal>
    )
  }

  if (type === FieldAuthErrorType.COOLDOWN) {
    return (
      <FieldAuthModal open tone="warning" title="잠시 후 다시 제보할 수 있어요" onClose={onBack}
        actions={[{ label: '확인', primary: true, onClick: onBack }]}>
        <p>{message || '같은 카페에는 60분 후에 다시 제보할 수 있어요.'}</p>
      </FieldAuthModal>
    )
  }

  if (type === FieldAuthErrorType.LOCATION_DENIED) {
    return (
      <FieldAuthModal open tone="warning" title="위치 권한을 허용해 주세요" onClose={onRescan}
        actions={[
          { label: '다시 시도', primary: true, onClick: onRetry },
          { label: '닫기', onClick: onRescan },
        ]}>
        <p>{message}</p>
        <ul className="qr-modal__steps">
          <li>iPhone: 설정 → 개인정보 보호 및 보안 → 위치 서비스 → Safari 웹 사이트 → 허용</li>
          <li>Android: 주소창 왼쪽 자물쇠 아이콘 → 권한 → 위치 허용</li>
        </ul>
        <p className="qr-modal__sub">
          <Link to="/" onClick={onRescan}>위치 없이 카페 둘러보기</Link>
        </p>
      </FieldAuthModal>
    )
  }

  return (
    <FieldAuthModal open tone="error" title="인증하지 못했어요" onClose={onRescan}
      actions={[
        { label: '다시 시도', primary: true, onClick: onRetry },
        { label: '닫기', onClick: onRescan },
      ]}>
      <p>{message || '잠시 후 다시 시도해 주세요.'}</p>
    </FieldAuthModal>
  )
}
