
const PAGE_GROUP_SIZE = 5

const PAGE_SIZE_OPTIONS = [
  10,
  20,
  50,
  100,
]

/**
 * 관리자 카페 목록 페이지네이션
 *
 * API 페이지 번호는 0부터 시작하고,
 * 사용자에게 표시되는 페이지 번호는 1부터 시작한다.
 */
export default function CafePagination({
  page = 0,
  size = 10,
  totalElements = 0,
  totalPages = 0,
  onPageChange,
  onSizeChange,
  isLoading = false,
}) {
  const hasItems = totalElements > 0

  const hasPrevious =
    hasItems && page > 0

  const hasNext =
    hasItems && page < totalPages - 1

  // 현재 페이지가 포함된 페이지 그룹
  const groupStart =
    Math.floor(page / PAGE_GROUP_SIZE) *
    PAGE_GROUP_SIZE

  const groupEnd = Math.min(
    groupStart + PAGE_GROUP_SIZE,
    totalPages,
  )

  const pageNumbers = Array.from(
    {
      length: Math.max(
        0,
        groupEnd - groupStart,
      ),
    },
    (_, index) => groupStart + index,
  )

  function handlePageChange(nextPage) {
    if (
      isLoading ||
      nextPage < 0 ||
      nextPage >= totalPages ||
      nextPage === page
    ) {
      return
    }

    onPageChange(nextPage)
  }

  function handleSizeChange(event) {
    const nextSize = Number(
      event.target.value,
    )

    if (
      isLoading ||
      !PAGE_SIZE_OPTIONS.includes(nextSize)
    ) {
      return
    }

    onSizeChange(nextSize)
  }

  return (
    <div className="admin-cafe-pagination">
      {/* 페이지 이동 */}
      <nav
        className="admin-cafe-pagination__navigation"
        aria-label="카페 목록 페이지 이동"
      >
        {/* 이전 페이지 */}
        <button
          type="button"
          className="admin-cafe-pagination__button"
          aria-label="이전 페이지"
          disabled={
            isLoading || !hasPrevious
          }
          onClick={() =>
            handlePageChange(page - 1)
          }
        >
          ‹
        </button>

        {/* 페이지 번호 */}
        {pageNumbers.map((pageNumber) => (
          <button
            key={pageNumber}
            type="button"
            className={
              'admin-cafe-pagination__button' +
              (pageNumber === page
                ? ' admin-cafe-pagination__button--active'
                : '')
            }
            aria-label={`${pageNumber + 1}페이지`}
            aria-current={
              pageNumber === page
                ? 'page'
                : undefined
            }
            disabled={isLoading}
            onClick={() =>
              handlePageChange(pageNumber)
            }
          >
            {pageNumber + 1}
          </button>
        ))}

        {/* 다음 페이지 */}
        <button
          type="button"
          className="admin-cafe-pagination__button"
          aria-label="다음 페이지"
          disabled={
            isLoading || !hasNext
          }
          onClick={() =>
            handlePageChange(page + 1)
          }
        >
          ›
        </button>

      </nav>

      {/* 페이지당 표시 개수 */}
      <div className="admin-cafe-pagination__size">
        <span aria-hidden="true">표시 개수:</span>
        <select
          aria-label="페이지당 표시 개수"
          value={size}
          onChange={handleSizeChange}
          disabled={isLoading}
        >
          {PAGE_SIZE_OPTIONS.map(
            (pageSize) => (
              <option
                key={pageSize}
                value={pageSize}
              >
                {pageSize}개씩 보기
              </option>
            ),
          )}
        </select>
      </div>
    </div>
  )
}
