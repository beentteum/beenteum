import { validateImageFile } from './validation'

const MAX_ADDITIONAL_IMAGES = 4

function inputError(detail, status = 400) {
  const error = new Error(detail)
  error.response = {
    status,
    data: {
      status,
      code: status === 409 ? 'RESOURCE_CONFLICT' : 'INVALID_INPUT_VALUE',
      detail,
    },
  }
  return error
}

function checkFile(file) {
  if (!file) throw inputError('이미지 파일을 선택해 주세요.')
  const message = validateImageFile(file)
  if (message) throw inputError(message)
}

export function hasCafeImageChanges(images = {}) {
  return Boolean(
    images.mainImageFile ||
    images.additionalImageFiles?.length ||
    images.removedImageIds?.length ||
    Object.keys(images.replacementImageFiles ?? {}).length,
  )
}

function getSlots(images) {
  const byId = new Map()
  const occupied = new Set()
  for (const image of images) {
    const id = String(image.imageId ?? '')
    const order = Number(image.sortOrder)
    const valid = image.imageType === 'MAIN'
      ? order === 0
      : image.imageType === 'ADDITIONAL' && Number.isInteger(order) && order >= 1 && order <= MAX_ADDITIONAL_IMAGES
    if (!id || image.sortOrder == null || byId.has(id) || !valid || occupied.has(order)) {
      throw inputError('기존 이미지 정보가 올바르지 않습니다. 다시 조회해 주세요.', 409)
    }
    byId.set(id, image)
    occupied.add(order)
  }
  return { byId, occupied }
}

/**
 * 화면을 처음 열었을 때의 이미지와 최신 상세 조회 결과를 비교한다.
 * 다른 관리자가 이미 교체하거나 삭제한 이미지를 무심코 덮어쓰지 않는다.
 * 조회와 쓰기 사이의 경쟁 조건까지 막는 서버 버전 검증은 아니다.
 */
function verifyTarget(expected, actual) {
  if (!expected || !actual ||
      expected.imageType !== actual.imageType ||
      Number(expected.sortOrder) !== Number(actual.sortOrder) ||
      expected.imageUrl !== actual.imageUrl) {
    throw inputError('기존 이미지가 다른 곳에서 변경되었습니다. 카페 정보를 다시 조회해 주세요.', 409)
  }
}

/**
 * 실제 이미지 작업 계획. 모든 입력을 검증한 뒤에만 작업을 반환한다.
 * 순서: 교체 -> 삭제 -> 등록. 삭제 후 등록은 별도 요청이며 원자적이지 않다.
 * baselineImages는 수정 화면에 최초 표시된 이미지 목록이다.
 */
export function buildCafeImageOperationPlan(
  images = {},
  currentImages = [],
  baselineImages = currentImages,
) {
  const { byId, occupied } = getSlots(currentImages)
  const { byId: baseline } = getSlots(baselineImages)
  const removed = new Set((images.removedImageIds ?? []).map(String))
  const replacements = images.replacementImageFiles ?? {}
  const additionalFiles = images.additionalImageFiles ?? []
  const replacePlan = []
  const deletePlan = []
  const uploadPlan = []

  // 삭제 요청은 최초 화면에 있던 이미지에 대해서만 허용한다.
  for (const id of removed) {
    const image = byId.get(id)
    verifyTarget(baseline.get(id), image)
    occupied.delete(Number(image.sortOrder))
    deletePlan.push({ kind: 'DELETE', imageId: id, filename: image.originalFilename })
  }

  const expectedMain = baselineImages.find((image) => image.imageType === 'MAIN')
  const currentMain = currentImages.find((image) => image.imageType === 'MAIN')

  if (images.mainImageFile) {
    checkFile(images.mainImageFile)
    if (expectedMain && !removed.has(String(expectedMain.imageId))) {
      verifyTarget(expectedMain, byId.get(String(expectedMain.imageId)))
      replacePlan.push({ kind: 'PUT', imageId: String(expectedMain.imageId), file: images.mainImageFile })
    } else {
      if (currentMain && !removed.has(String(currentMain.imageId))) {
        throw inputError('대표 이미지가 이미 등록되어 있습니다. 다시 조회해 주세요.', 409)
      }
      uploadPlan.push({ kind: 'POST', file: images.mainImageFile, imageType: 'MAIN', sortOrder: 0 })
      occupied.add(0)
    }
  }

  for (const [id, file] of Object.entries(replacements)) {
    const image = byId.get(id)
    if (removed.has(id)) throw inputError('같은 이미지를 동시에 교체하고 삭제할 수 없습니다.')
    verifyTarget(baseline.get(id), image)
    if (image.imageType !== 'ADDITIONAL') throw inputError('추가 이미지만 개별 교체할 수 있습니다.')
    checkFile(file)
    replacePlan.push({ kind: 'PUT', imageId: id, file })
  }

  const availableOrders = []
  for (let order = 1; order <= MAX_ADDITIONAL_IMAGES; order += 1) {
    if (!occupied.has(order)) availableOrders.push(order)
  }
  if (additionalFiles.length > availableOrders.length) {
    throw inputError('추가 이미지는 최대 4장까지 등록할 수 있습니다.', 409)
  }
  additionalFiles.forEach((file, index) => {
    checkFile(file)
    uploadPlan.push({ kind: 'POST', file, imageType: 'ADDITIONAL', sortOrder: availableOrders[index] })
  })
  return [...replacePlan, ...deletePlan, ...uploadPlan]
}
