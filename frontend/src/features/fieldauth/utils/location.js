import { FieldAuthError, FieldAuthErrorType } from '../services/fieldAuthApi'

/**
 * 현재 위치 1회 조회. 좌표는 인증 요청에만 쓰고 저장하지 않는다.
 * 주의: 휴대폰에서 http://<IP> 로 접속하면 브라우저가 위치/카메라를 막는다 (https 또는 localhost 필요).
 */
export function getCurrentLocation({ timeout = 10000 } = {}) {
  return new Promise((resolve, reject) => {
    if (typeof navigator === 'undefined' || !navigator.geolocation) {
      reject(new FieldAuthError(FieldAuthErrorType.LOCATION_UNAVAILABLE, '이 브라우저에서는 위치 확인을 사용할 수 없어요.'))
      return
    }
    navigator.geolocation.getCurrentPosition(
      (position) => resolve({
        latitude: position.coords.latitude,
        longitude: position.coords.longitude,
        accuracy: position.coords.accuracy,
      }),
      (error) => {
        if (error.code === error.PERMISSION_DENIED) {
          reject(new FieldAuthError(FieldAuthErrorType.LOCATION_DENIED, '위치 권한이 꺼져 있어 현장 인증을 할 수 없어요.'))
          return
        }
        const message = error.code === error.TIMEOUT
          ? '위치 확인 시간이 초과되었어요. 다시 시도해 주세요.'
          : '현재 위치를 확인하지 못했어요. 잠시 후 다시 시도해 주세요.'
        reject(new FieldAuthError(FieldAuthErrorType.LOCATION_UNAVAILABLE, message))
      },
      { enableHighAccuracy: true, timeout, maximumAge: 0 },
    )
  })
}
