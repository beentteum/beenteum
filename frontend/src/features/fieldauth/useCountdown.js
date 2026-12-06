import { useEffect, useState } from 'react'

/** 만료 시각(ms)까지 남은 초. 1초마다 갱신된다. */
export function useCountdown(expiresAtMs) {
  const [now, setNow] = useState(() => Date.now())

  useEffect(() => {
    if (!expiresAtMs) return undefined
    const timer = setInterval(() => setNow(Date.now()), 1000)
    return () => clearInterval(timer)
  }, [expiresAtMs])

  if (!expiresAtMs) return 0
  return Math.max(0, Math.ceil((expiresAtMs - now) / 1000))
}

export function formatSeconds(totalSeconds) {
  const minutes = Math.floor(totalSeconds / 60)
  const seconds = totalSeconds % 60
  return `${String(minutes).padStart(2, '0')}:${String(seconds).padStart(2, '0')}`
}
