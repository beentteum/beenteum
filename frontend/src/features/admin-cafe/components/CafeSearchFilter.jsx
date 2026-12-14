
import {
  REGISTRATION_STATUS_LABELS,
} from '../mocks/adminCafeMock'
import AdminIcon from '../../admin/components/AdminIcon'

/**
 * 관리자 카페 목록 검색 및 필터 컴포넌트
 *
 * 검색 조건은 부모 페이지에서 관리한다.
 * 조회 버튼 또는 Enter 입력 시 검색을 요청한다.
 */
export default function CafeSearchFilter({
  filters,
  regions = [],
  onChange,
  onSearch,
  onReset,
  isLoading = false,
}) {
  function handleChange(event) {
    const { name, value } = event.target

    onChange({
      ...filters,
      [name]: value,
    })
  }

  function handleSubmit(event) {
    event.preventDefault()

    if (!isLoading) {
      onSearch()
    }
  }

  return (
    <form
      className="admin-cafe-filter"
      onSubmit={handleSubmit}
      aria-label="카페 검색 및 필터"
      aria-busy={isLoading}
    >
      <div className="admin-cafe-filter__fields">
        {/* 검색어 */}
        <div className="admin-cafe-filter__field admin-cafe-filter__field--keyword">
          <label htmlFor="admin-cafe-keyword">
            카페명 또는 주소 검색
          </label>

          <span className="admin-cafe-filter__search">
          <input
            id="admin-cafe-keyword"
            name="q"
            type="search"
            value={filters.q ?? ''}
            onChange={handleChange}
            placeholder="검색어를 입력하세요"
            maxLength={200}
            disabled={isLoading}
          />
            <AdminIcon name="search" />
          </span>
        </div>

        {/* 지역 */}
        <div className="admin-cafe-filter__field">
          <label htmlFor="admin-cafe-region">
            지역 선택
          </label>

          <select
            id="admin-cafe-region"
            name="region"
            value={filters.region ?? ''}
            onChange={handleChange}
            disabled={isLoading}
          >
            <option value="">
              전체 지역
            </option>

            {regions.map((region) => (
              <option
                key={region}
                value={region}
              >
                {region}
              </option>
            ))}
          </select>
        </div>

        {/* 정보 등록 상태 */}
        <div className="admin-cafe-filter__field">
          <label htmlFor="admin-cafe-registration-status">
            정보 등록 상태
          </label>

          <select
            id="admin-cafe-registration-status"
            name="registrationStatus"
            value={filters.registrationStatus ?? ''}
            onChange={handleChange}
            disabled={isLoading}
          >
            <option value="">
              전체 상태
            </option>

            {Object.entries(
              REGISTRATION_STATUS_LABELS,
            ).map(([value, label]) => (
              <option
                key={value}
                value={value}
              >
                {label}
              </option>
            ))}
          </select>
        </div>
      {/* 검색 및 초기화 버튼 */}
      <div className="admin-cafe-filter__actions">
        <button
          type="button"
          className="admin-cafe-button admin-cafe-button--secondary"
          onClick={onReset}
          disabled={isLoading}
        >
          초기화
        </button>

        <button
          type="submit"
          className="admin-cafe-button admin-cafe-button--primary"
          disabled={isLoading}
        >
          <AdminIcon name="search" />
          {isLoading ? '조회 중...' : '조회'}
        </button>
      </div>
      </div>
    </form>
  )
}
