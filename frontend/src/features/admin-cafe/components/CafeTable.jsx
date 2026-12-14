
import {
  REGISTRATION_STATUS_LABELS,
} from '../mocks/adminCafeMock'

import {
  formatDate,
  formatAddress,
  formatSeatCount,
  formatBusinessHours,
} from '../utils/formatters'

const SORT_OPTIONS = [
  {
    value: 'CREATED_DESC',
    label: '최근 등록순',
  },
  {
    value: 'CREATED_ASC',
    label: '오래된 등록순',
  },
  {
    value: 'UPDATED_DESC',
    label: '최근 수정순',
  },
  {
    value: 'NAME_ASC',
    label: '카페명순',
  },
]

const STATUS_VARIANTS = {
  COMPLETED: 'completed',
  PENDING: 'pending',
  NEEDS_UPDATE: 'needs-update',
}

/**
 * 카페 목록의 정보 등록 상태 표시
 */
function RegistrationStatus({ status }) {
  const variant =
    STATUS_VARIANTS[status] ?? 'unknown'

  const label =
    REGISTRATION_STATUS_LABELS[status] ??
    '미확인'

  return (
    <span
      className={
        `admin-cafe-status ` +
        `admin-cafe-status--${variant}`
      }
    >
      {label}
    </span>
  )
}

/**
 * 관리자 카페 목록 테이블
 *
 * 데이터 조회와 페이지 상태는 부모에서 관리한다.
 */
export default function CafeTable({
  items = [],
  totalElements = 0,
  sort = 'CREATED_DESC',
  onSortChange,
  onDetail,
  onEdit,
  onDelete,
  onRetry,
  isLoading = false,
  error = null,
  isFiltered = false,
}) {
  return (
    <section
      className="admin-cafe-table-section"
      aria-label="카페 목록"
      aria-busy={isLoading}
    >
      {/* 목록 상단 */}
      <div className="admin-cafe-table__header">
        <div className="admin-cafe-table__count">
          전체{' '}
          <strong>
            {isLoading || error
              ? '-'
              : totalElements.toLocaleString('ko-KR')}
          </strong>
          개
        </div>

        <select
          className="admin-cafe-table__sort"
          aria-label="카페 목록 정렬"
          value={sort}
          disabled={isLoading}
          onChange={(event) =>
            onSortChange(event.target.value)
          }
        >
          {SORT_OPTIONS.map(({ value, label }) => (
            <option
              key={value}
              value={value}
            >
              {label}
            </option>
          ))}
        </select>
      </div>

      {/* 테이블 */}
      <div className="admin-cafe-table__scroll">
        <table className="admin-cafe-table">
          <thead>
            <tr>
              <th scope="col">카페명</th>
              <th scope="col">주소</th>
              <th scope="col">지역</th>
              <th scope="col">영업시간</th>
              <th scope="col">좌석 정보</th>
              <th scope="col">정보 등록 상태</th>
              <th scope="col">최근 수정일</th>
              <th scope="col">관리</th>
            </tr>
          </thead>

          <tbody>
            {isLoading ? (
              <tr>
                <td colSpan={8}>
                  <div
                    className="admin-cafe-table__state"
                    role="status"
                  >
                    카페 목록을 불러오는 중입니다.
                  </div>
                </td>
              </tr>
            ) : error ? (
              <tr>
                <td colSpan={8}>
                  <div
                    className="admin-cafe-table__state"
                    role="alert"
                  >
                    <p>
                      카페 목록을 불러오지 못했습니다.
                    </p>

                    <button
                      type="button"
                      className="admin-cafe-button admin-cafe-button--secondary"
                      onClick={onRetry}
                    >
                      다시 조회
                    </button>
                  </div>
                </td>
              </tr>
            ) : items.length === 0 ? (
              <tr>
                <td colSpan={8}>
                  <div
                    className="admin-cafe-table__state"
                    role="status"
                  >
                    {isFiltered
                      ? '검색 조건에 해당하는 카페가 없습니다.'
                      : '등록된 카페가 없습니다.'}
                  </div>
                </td>
              </tr>
            ) : (
              items.map((cafe) => (
                <tr key={cafe.cafeId}>
                  {/* 카페명 */}
                  <td>
                    <button
                      type="button"
                      className="admin-cafe-table__name"
                      onClick={() =>
                        onDetail(cafe.cafeId)
                      }
                    >
                      {cafe.name}
                    </button>
                  </td>

                  {/* 주소 */}
                  <td className="admin-cafe-table__address">
                    {formatAddress(cafe)}
                  </td>

                  {/* 지역 */}
                  <td>
                    {cafe.region || '-'}
                  </td>

                  {/* 영업시간 */}
                  <td>
                    {formatBusinessHours(
                      cafe.businessHours,
                    )}
                  </td>

                  {/* 좌석 정보 */}
                  <td>
                    {formatSeatCount(cafe.seatCount)}
                  </td>

                  {/* 정보 등록 상태 */}
                  <td>
                    <RegistrationStatus
                      status={cafe.registrationStatus}
                    />
                  </td>

                  {/* 최근 수정일 */}
                  <td>
                    {formatDate(cafe.updatedAt)}
                  </td>

                  {/* 관리 버튼 */}
                  <td>
                    <div className="admin-cafe-table__actions">
                      <button
                        type="button"
                        className="admin-cafe-table__action"
                        aria-label={`${cafe.name} 상세보기`}
                        onClick={() =>
                          onDetail(cafe.cafeId)
                        }
                      >
                        상세보기
                      </button>

                      <button
                        type="button"
                        className="admin-cafe-table__action"
                        aria-label={`${cafe.name} 수정`}
                        onClick={() =>
                          onEdit(cafe.cafeId)
                        }
                      >
                        수정
                      </button>

                      <button
                        type="button"
                        className="admin-cafe-table__action admin-cafe-table__action--danger"
                        aria-label={`${cafe.name} 삭제`}
                        onClick={() =>
                          onDelete(cafe)
                        }
                      >
                        삭제
                      </button>
                    </div>
                  </td>
                </tr>
              ))
            )}
          </tbody>
        </table>
      </div>
    </section>
  )
}
