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
  denied: '카메라 권한이 꺼져 있어요. 아래에 코드를 직접 입력해 주세요.',
  error: '카메라를 열 수 없어요. 아래에 코드를 직접 입력해 주세요.',
  unsupported: '이 브라우저는 앱 안 QR 스캔을 지원하지 않아요. 휴대폰 기본 카메라로 QR을 찍거나 아래에 코드를 입력해 주세요.',
}

export default function QrScanner({ onDetect, paused = false }) {
  const videoRef = useRef(null)
  const onDetectRef = useRef(onDetect)
  const supported = isQrScanSupported()
  const [status, setStatus] = useState(supported ? 'starting' : 'unsupported')

  useEffect(() => {
    onDetectRef.current = onDetect
  }, [onDetect])

  useEffect(() => {
    if (paused || !supported) return undefined
    let cancelled = false
    let stream = null
    let timer = null

    async function start() {
      try {
        stream = await navigator.mediaDevices.getUserMedia({ video: { facingMode: 'environment' }, audio: false })
        if (cancelled) {
          stream.getTracks().forEach((track) => track.stop())
          return
        }
        const video = videoRef.current
        if (!video) {
          stream.getTracks().forEach((track) => track.stop())
          return
        }
        video.srcObject = stream
        await video.play()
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
        if (!cancelled) setStatus(error?.name === 'NotAllowedError' ? 'denied' : 'error')
      }
    }

    start()
    return () => {
      cancelled = true
      if (timer) clearInterval(timer)
      stream?.getTracks().forEach((track) => track.stop())
    }
  }, [paused, supported])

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
    </section>
  )
}
