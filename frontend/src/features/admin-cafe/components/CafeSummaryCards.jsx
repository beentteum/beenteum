
const SUMMARY_ITEMS = [
  {
    key: 'totalCount',
    label: '전체 등록 카페',
    variant: 'total',
  },
  {
    key: 'completedCount',
    label: '등록 완료',
    variant: 'completed',
  },
  {
    key: 'pendingCount',
    label: '검토 중',
    variant: 'pending',
  },
  {
    key: 'needsUpdateCount',
    label: '정보 보완 필요',
    variant: 'needs-update',
  },
]

/**
 * 관리자 공간 정보 관리 상단 통계 카드
 *
 * API에서 조회한 카페 등록 현황을 표시한다.
 */
export default function CafeSummaryCards({
  summary,
  isLoading = false,
  isError = false,
}) {
  return (
    <section
      className="admin-cafe-summary"
      aria-label="카페 등록 현황"
      aria-busy={isLoading}
    >
      {SUMMARY_ITEMS.map(({ key, label, variant }) => {
        const count = summary?.[key]

        return (
          <article
            key={key}
            className={
              `admin-cafe-summary__card ` +
              `admin-cafe-summary__card--${variant}`
            }
          >
            <span className="admin-cafe-summary__label">
              {label}
            </span>

            <div className="admin-cafe-summary__value">
              {isLoading ? (
                <span
                  className="admin-cafe-summary__skeleton"
                  role="status"
                  aria-label={`${label} 조회 중`}
                />
              ) : isError || count == null ? (
                <span
                  className="admin-cafe-summary__empty"
                  aria-label={`${label} 조회 불가`}
                >
                  -
                </span>
              ) : (
                <>
                  <strong>
                    {count.toLocaleString('ko-KR')}
                  </strong>

                  <span className="admin-cafe-summary__unit">
                    개
                  </span>
                </>
              )}
            </div>
          </article>
        )
      })}
    </section>
  )
}
