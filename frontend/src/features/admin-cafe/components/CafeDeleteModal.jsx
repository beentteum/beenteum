
import { useEffect, useRef } from 'react'
import { formatAddress } from '../utils/formatters'

/**
 * 관리자 카페 삭제 확인 모달
 *
 * 실제 삭제 API 요청은 부모 페이지에서 처리한다.
 * 삭제는 물리적 삭제가 아닌 Soft Delete 방식이다.
 */
export default function CafeDeleteModal({
  cafe = null,
  isDeleting = false,
  error = null,
  onClose,
  onConfirm,
}) {
  const dialogRef = useRef(null)
  const isOpen = Boolean(cafe)

  useEffect(() => {
    const dialog = dialogRef.current

    if (!dialog) {
      return
    }

    if (isOpen && !dialog.open) {
      dialog.showModal()
    } else if (!isOpen && dialog.open) {
      dialog.close()
    }
  }, [isOpen])

  function handleClose() {
    if (!isDeleting) {
      onClose()
    }
  }

  function handleCancel(event) {
    event.preventDefault()
    handleClose()
  }

  function handleBackdropClick(event) {
    if (event.target === event.currentTarget) {
      handleClose()
    }
  }

  function handleConfirm() {
    if (!cafe || isDeleting) {
      return
    }

    onConfirm(cafe.cafeId)
  }

  const errorMessage =
    error?.response?.data?.detail ||
    '카페 삭제에 실패했습니다. 다시 시도해 주세요.'

  return (
    <dialog
      ref={dialogRef}
      className="admin-cafe-delete-modal"
      aria-labelledby="admin-cafe-delete-title"
      aria-describedby="admin-cafe-delete-description"
      onCancel={handleCancel}
      onClick={handleBackdropClick}
      aria-busy={isDeleting}
    >
      {cafe && (
        <div className="admin-cafe-delete-modal__content">
          {/* 모달 헤더 */}
          <header className="admin-cafe-delete-modal__header">
            <h2 id="admin-cafe-delete-title">
              카페 삭제
            </h2>

            <button
              type="button"
              className="admin-cafe-delete-modal__close"
              aria-label="삭제 확인 창 닫기"
              onClick={handleClose}
              disabled={isDeleting}
            >
              ×
            </button>
          </header>

          {/* 모달 본문 */}
          <div className="admin-cafe-delete-modal__body">
            <div
              className="admin-cafe-delete-modal__icon"
              aria-hidden="true"
            >
              !
            </div>

            <h3>
              해당 카페를 삭제하시겠습니까?
            </h3>

            {/* 삭제 대상 정보 */}
            <div className="admin-cafe-delete-modal__target">
              <strong>
                {cafe.name}
              </strong>

              <p>
                {formatAddress(cafe)}
              </p>
            </div>

            {/* Soft Delete 안내 */}
            <p
              id="admin-cafe-delete-description"
              className="admin-cafe-delete-modal__description"
            >
              삭제된 카페는 사용자 서비스에서
              노출되지 않습니다.
              기존 제보 및 혼잡도 통계는
              보존됩니다.
            </p>

            {/* 삭제 실패 안내 */}
            {error && (
              <div
                className="admin-cafe-delete-modal__error"
                role="alert"
              >
                {errorMessage}
              </div>
            )}
          </div>

          {/* 모달 하단 버튼 */}
          <footer className="admin-cafe-delete-modal__actions">
            <button
              type="button"
              className="admin-cafe-button admin-cafe-button--secondary"
              onClick={handleClose}
              disabled={isDeleting}
              autoFocus
            >
              취소
            </button>

            <button
              type="button"
              className="admin-cafe-button admin-cafe-button--danger"
              onClick={handleConfirm}
              disabled={isDeleting}
            >
              {isDeleting ? '삭제 중...' : '삭제'}
            </button>
          </footer>
        </div>
      )}
    </dialog>
  )
}
