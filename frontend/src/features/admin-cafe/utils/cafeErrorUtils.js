export function getCafeErrorMessage(error, fallback = '요청을 처리하지 못했습니다.') {
  if (error?.saveOutcomeUnknown) return error.message
  const status = error?.response?.status
  const detail = error?.response?.data?.detail
  switch (status) {
    case 401: return '관리자 인증이 만료되었거나 로그인이 필요합니다. 다시 로그인해 주세요.'
    case 403: return '관리자 권한이 필요합니다.'
    case 404: return '요청한 카페 또는 이미지를 찾을 수 없습니다.'
    case 409: return (detail || '현재 데이터와 충돌하는 변경사항이 있습니다.') + ' 최신 정보를 다시 확인해 주세요.'
    case 413: return '업로드 파일의 허용 크기를 초과했습니다.'
    default:
      if (!status && error?.code === 'ERR_NETWORK') return '서버에 연결할 수 없습니다. 저장 여부를 확인해 주세요.'
      if (status >= 500) return '서버 오류가 발생했습니다. 저장 여부를 확인해 주세요.'
      return typeof detail === 'string' && detail ? detail : fallback
  }
}
