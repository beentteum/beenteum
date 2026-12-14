import { getCafeErrorMessage } from '../utils/cafeErrorUtils'
import { apiClient } from '../../../shared/api/client'

function getImageBasePath(cafeId) {
  return `/api/admin/cafes/${encodeURIComponent(cafeId)}/images`
}

/** 이미지 신규 등록: multipart boundary는 브라우저/Axios가 설정한다. */
export async function uploadAdminCafeImage(cafeId, { file, imageType, sortOrder }) {
  const formData = new FormData()
  formData.append('file', file)
  formData.append('imageType', imageType)
  formData.append('sortOrder', String(sortOrder))
  const response = await apiClient.post(getImageBasePath(cafeId), formData)
  return response.data.data
}

/** 기존 이미지 교체: imageId, 이미지 유형, 정렬 순서를 유지한다. */
export async function replaceAdminCafeImage(cafeId, imageId, file) {
  const formData = new FormData()
  formData.append('file', file)
  const response = await apiClient.put(
    `${getImageBasePath(cafeId)}/${encodeURIComponent(imageId)}`, formData,
  )
  return response.data.data
}

export async function deleteAdminCafeImage(cafeId, imageId) {
  const response = await apiClient.delete(`${getImageBasePath(cafeId)}/${encodeURIComponent(imageId)}`)
  return response.data.data
}

/** 각 작업은 독립된 API 요청이다. 실패한 요청을 자동으로 재시도하지 않는다. */
export async function executeCafeImageOperations(cafeId, plan) {
  const result = {
    completed: true,
    totalCount: plan.length,
    completedCount: 0,
    uploadedCount: 0,
    replacedCount: 0,
    deletedCount: 0,
    failedOperation: null,
    errorMessage: null,
  }
  for (const item of plan) {
    try {
      switch (item.kind) {
        case 'POST':
          await uploadAdminCafeImage(cafeId, item)
          result.uploadedCount += 1
          break
        case 'PUT':
          await replaceAdminCafeImage(cafeId, item.imageId, item.file)
          result.replacedCount += 1
          break
        case 'DELETE':
          await deleteAdminCafeImage(cafeId, item.imageId)
          result.deletedCount += 1
          break
        default:
          throw new Error('알 수 없는 이미지 작업입니다.')
      }
      result.completedCount += 1
    } catch (error) {
      result.completed = false
      result.failedOperation = item.kind
      result.errorMessage = getCafeErrorMessage(error, '이미지 작업 결과를 확인할 수 없습니다.')
      break
    }
  }
  return result
}

/** 기존 등록·수정 페이지에서 사용하는 안내 함수는 그대로 유지한다. */
export function getCafeSaveNotice(result, defaultNotice) {
  const images = result?.imageOperations
  if (!images || images.totalCount === 0) return defaultNotice
  const counts = [
    images.uploadedCount ? `등록 ${images.uploadedCount}장` : '',
    images.replacedCount ? `교체 ${images.replacedCount}장` : '',
    images.deletedCount ? `삭제 ${images.deletedCount}장` : '',
  ].filter(Boolean).join(', ')
  if (images.completed) {
    return `${defaultNotice} 이미지 ${counts} 완료.`
  }
  const info = result.cafeInfoSaved
    ? '카페 정보는 저장되었으나 이미지 작업이 중단되었습니다.'
    : '이미지 작업이 중단되었습니다.'
  return `${info} ` +
    `완료 응답 확인: ${images.completedCount}/${images.totalCount}건` +
    `${counts ? ` (${counts})` : ''}. ${images.errorMessage} ` +
    '실패한 요청도 실제 서버에 반영되었을 수 있습니다. 상세 정보를 다시 확인한 뒤 필요한 작업만 진행해 주세요.'
}
