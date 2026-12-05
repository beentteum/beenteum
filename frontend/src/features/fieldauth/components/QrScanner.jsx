import { useEffect, useRef, useState } from 'react'

/** 브라우저 내장 QR 인식(BarcodeDetector) 지원 여부. Chrome/Android 지원, iOS Safari 는 미지원 → 직접 입력 사용 */
function isQrScanSupported() {
  return typeof window !== 'undefined'
    && 'BarcodeDetector' in window
    && Boolean(navigator.mediaDevices?.getUserMedia)
}

const STATUS_TEXT = {
  starting: '카메라를 준비하고 있어요…',
  scanning: '사각형 안에 카페 QR 코드를 맞춰 주세요',
  denied: '카메라 권한이 꺼져 있어요. 주소창 왼쪽 아이콘에서 카메라를 허용한 뒤 다시 시도해 주세요.',
  notFound: '사용할 수 있는 카메라를 찾지 못했어요. 아래에 코드를 직접 입력해 주세요.',
  busy: '다른 앱이 카메라를 사용 중이에요. 그 앱을 닫고 다시 시도해 주세요.',
  insecure: '카메라는 https 또는 localhost 주소에서만 사용할 수 있어요. 아래에 코드를 직접 입력해 주세요.',
  error: '카메라를 열지 못했어요. 다시 시도하거나 아래에 코드를 직접 입력해 주세요.',
  unsupported: '이 브라우저는 앱 안 QR 스캔을 지원하지 않아요. 휴대폰 기본 카메라로 QR을 찍거나 아래에 코드를 입력해 주세요.',
}

const RETRYABLE = new Set(['denied', 'busy', 'error'])

/** getUserMedia / video.play 오류 → 화면 상태 */
function toCameraStatus(error, phase) {
  if (typeof window !== 'undefined' && window.isSecureContext === false) return 'insecure'
  switch (error?.name) {
    case 'NotAllowedError':
    case 'SecurityError':
      // play() 의 NotAllowedError 는 자동재생 정책이라 권한 문제가 아님
      return phase === 'permission' ? 'denied' : 'error'
    case 'NotFoundError':
    case 'OverconstrainedError':
      return 'notFound'
    case 'NotReadableError':
    case 'AbortError':
      return 'busy'
    default:
      return 'error'
  }
}

export default function QrScanner({ onDetect, paused = false }) {
  const videoRef = useRef(null)
  const onDetectRef = useRef(onDetect)
  const supported = isQrScanSupported()
  const [status, setStatus] = useState(supported ? 'starting' : 'unsupported')
  const [attempt, setAttempt] = useState(0)

  useEffect(() => {
    onDetectRef.current = onDetect
  }, [onDetect])

  const active = supported && !paused && (status === 'starting' || status === 'scanning')

  useEffect(() => {
    if (!active) return undefined
    let cancelled = false
    let stream = null
    let timer = null
    let phase = 'permission'
    // cleanup 에서 쓸 video 요소는 effect 시작 시점에 잡아 둔다
    const video = videoRef.current

    async function start() {
      try {
        stream = await navigator.mediaDevices.getUserMedia({ video: { facingMode: 'environment' }, audio: false })
        if (cancelled || !video) {
          // 정리(cleanup)가 먼저 끝난 경우 여기서 카메라를 꺼야 불이 계속 켜져 있지 않다
          stream.getTracks().forEach((track) => track.stop())
          return
        }
        phase = 'play'
        video.srcObject = stream
        await video.play()
        if (cancelled) return
        setStatus('scanning')

        const detector = new window.BarcodeDetector({ formats: ['qr_code'] })
        timer = setInterval(async () => {
          if (cancelled || video.readyState < 2) return
          try {
            const codes = await detector.detect(video)
            if (!cancelled && codes.length > 0 && codes[0].rawValue) onDetectRef.current?.(codes[0].rawValue)
          } catch {
            // 프레임 인식 실패는 다음 프레임에서 다시 시도
          }
        }, 400)
      } catch (error) {
        if (!cancelled) setStatus(toCameraStatus(error, phase))
      }
    }

    start()
    return () => {
      cancelled = true
      if (timer) clearInterval(timer)
      stream?.getTracks().forEach((track) => track.stop())
      if (video) video.srcObject = null
    }
    // status 는 starting/scanning 사이 전환에서 카메라를 다시 켜지 않도록 active 로만 판단한다
  }, [active, attempt])

  const retry = () => {
    setStatus('starting')
    setAttempt((count) => count + 1)
  }

  const showVideo = supported && (status === 'starting' || status === 'scanning')

  return (
    <section className="qr-scanner" aria-label="QR 코드 스캔">
      <div className={`qr-scanner__frame${showVideo ? '' : ' qr-scanner__frame--off'}`}>
        {showVideo ? (
          <video ref={videoRef} className="qr-scanner__video" muted playsInline />
        ) : (
          <span className="qr-scanner__placeholder" aria-hidden="true">QR</span>
        )}
        <span className="qr-scanner__guide" aria-hidden="true" />
      </div>
      <p className="qr-scanner__status" role="status">{STATUS_TEXT[status]}</p>
      {RETRYABLE.has(status) && (
        <button type="button" className="qr-button qr-scanner__retry" onClick={retry}>
          카메라 다시 시도
        </button>
      )}
    </section>
  )
}
