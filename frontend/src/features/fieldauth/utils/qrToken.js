/**
 * QR 에서 읽은 값 → 서버에 보낼 qrToken.
 * QR 에 URL(예: https://beenteum.app/qr-auth?token=abc)이 들어 있으면 token 파라미터를 꺼내고,
 * 그냥 문자열이면 그대로 사용한다.
 */
export function extractQrToken(rawValue) {
  const value = String(rawValue ?? '').trim()
  if (!value) return ''
  try {
    const url = new URL(value)
    return (url.searchParams.get('token') || url.searchParams.get('qr') || '').trim()
  } catch {
    return value
  }
}
