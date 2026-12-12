import { SEOUL_DISTRICTS } from '../utils/cafeRegion'
import { useEffect, useRef, useState } from 'react'
import { Link, useLocation, useNavigate } from 'react-router'
import CafeSummaryCards from '../components/CafeSummaryCards'
import CafeSearchFilter from '../components/CafeSearchFilter'
import CafeTable from '../components/CafeTable'
import CafePagination from '../components/CafePagination'
import CafeDeleteModal from '../components/CafeDeleteModal'

import {
  getAdminCafeSummary,
  getAdminCafeList,
  deleteAdminCafe,
  isAdminCafeMockMode,
} from '../services/adminCafeApi'

import '../styles/adminCafe.css'
import '../styles/adminCafeNotice.css'
import { getCafeErrorMessage } from '../utils/cafeErrorUtils'

const DEFAULT_FILTERS = {
  q: '',
  region: '',
  registrationStatus: '',
}

const DEFAULT_QUERY = {
  ...DEFAULT_FILTERS,
  sort: 'CREATED_DESC',
  page: 0,
  size: 10,
}

const REGION_OPTIONS = SEOUL_DISTRICTS

const EMPTY_LIST = {
  items: [],
  totalElements: 0,
  totalPages: 0,
  hasNext: false,
}

/**
 * 관리자 공간 정보 관리 페이지
 *
 * 통계, 검색, 필터, 목록, 정렬,
 * 페이지네이션 및 삭제 상태를 관리한다.
 */
export default function AdminCafeListPage() {
  const navigate = useNavigate()
  const location = useLocation()

  // 검색 입력값 및 실제 조회 조건
  const [filters, setFilters] = useState({
    ...DEFAULT_FILTERS,
  })

  const [query, setQuery] = useState({
    ...DEFAULT_QUERY,
  })

  // 통계 상태
  const [summary, setSummary] = useState(null)
  const [isSummaryLoading, setIsSummaryLoading] =
    useState(true)

  const [summaryError, setSummaryError] =
    useState(null)

  // 목록 상태
  const [list, setList] = useState({
    ...EMPTY_LIST,
  })

  const [isListLoading, setIsListLoading] =
    useState(true)

  const [listError, setListError] =
    useState(null)

  // 재조회 상태
  const [summaryRevision, setSummaryRevision] =
    useState(0)

  const [listRevision, setListRevision] =
    useState(0)

  // 삭제 상태
  const [selectedCafe, setSelectedCafe] =
    useState(null)

  const [isDeleting, setIsDeleting] =
    useState(false)

  const [deleteError, setDeleteError] =
    useState(null)

  const deletingRef = useRef(false)

  // 사용자 안내 메시지
const [notice, setNotice] = useState(
  () => location.state?.notice ?? '',
)
useEffect(() => {
  if (location.state?.notice) {
    navigate(
      {
        pathname: location.pathname,
        search: location.search,
        hash: location.hash,
      },
      {
        replace: true,
        state: null,
      },
    )
  }
}, [location, navigate])
  const isWarningNotice = notice.startsWith('카페 정보는 저장되었으나 이미지 작업이 중단되었습니다.') || notice.startsWith('이미지 작업이 중단되었습니다.')
  const needsLogin = [summaryError, listError, deleteError].some((error) => error?.response?.status === 401)
  const isFiltered = Boolean(
    query.q ||
    query.region ||
    query.registrationStatus,
  )

  const isBusy = isListLoading || isDeleting

  /**
   * 카페 현황 통계 조회
   */
  useEffect(() => {
    let cancelled = false

    async function loadSummary() {
      setIsSummaryLoading(true)
      setSummaryError(null)

      try {
        const result =
          await getAdminCafeSummary()

        if (!cancelled) {
          setSummary(result)
        }
      } catch (error) {
        if (!cancelled) {
          setSummaryError(error)
        }
      } finally {
        if (!cancelled) {
          setIsSummaryLoading(false)
        }
      }
    }

    loadSummary()

    return () => {
      cancelled = true
    }
  }, [summaryRevision])

  /**
   * 카페 목록 조회
   */
  useEffect(() => {
    let cancelled = false

    async function loadList() {
      setIsListLoading(true)
      setListError(null)

      try {
        const result =
          await getAdminCafeList(query)

        if (cancelled) {
          return
        }

        // 삭제 등으로 현재 페이지가 유효하지 않으면
        // 마지막으로 조회 가능한 페이지로 이동한다.
        const lastPage = Math.max(
          0,
          result.totalPages - 1,
        )

        if (query.page > lastPage) {
          setQuery((previous) => ({
            ...previous,
            page: lastPage,
          }))

          return
        }

        setList(result)
      } catch (error) {
        if (!cancelled) {
          setList({
            ...EMPTY_LIST,
          })

          setListError(error)
        }
      } finally {
        if (!cancelled) {
          setIsListLoading(false)
        }
      }
    }

    loadList()

    return () => {
      cancelled = true
    }
  }, [query, listRevision])

  /**
   * 검색 조건 적용
   */
  function handleSearch() {
    setQuery((previous) => ({
      ...previous,
      ...filters,
      q: filters.q.trim(),
      page: 0,
    }))
  }

  /**
   * 검색 및 필터 초기화
   */
  function handleReset() {
    setFilters({
      ...DEFAULT_FILTERS,
    })

    setQuery((previous) => ({
      ...previous,
      ...DEFAULT_FILTERS,
      page: 0,
    }))
  }

  /**
   * 목록 정렬 변경
   */
  function handleSortChange(sort) {
    setQuery((previous) => ({
      ...previous,
      sort,
      page: 0,
    }))
  }

  /**
   * 페이지 이동
   */
  function handlePageChange(page) {
    setQuery((previous) => ({
      ...previous,
      page,
    }))
  }

  /**
   * 페이지당 표시 개수 변경
   */
  function handleSizeChange(size) {
    setQuery((previous) => ({
      ...previous,
      size,
      page: 0,
    }))
  }

  /**
   * 목록 재조회
   */
  function handleListRetry() {
    setListRevision(
      (previous) => previous + 1,
    )
  }

  /**
   * 통계 재조회
   */
  function handleSummaryRetry() {
    setSummaryRevision(
      (previous) => previous + 1,
    )
  }

  /**
   * 카페 신규 등록 화면 이동
   */
  function handleCreate() {
    navigate('/admin/spaces/new')
  }

  /**
   * 카페 상세 화면 이동
   */
  function handleDetail(cafeId) {
    navigate(
      `/admin/spaces/${encodeURIComponent(cafeId)}`,
    )
  }

  /**
   * 카페 수정 화면 이동
   */
  function handleEdit(cafeId) {
    navigate(
      `/admin/spaces/${encodeURIComponent(cafeId)}/edit`,
    )
  }

  /**
   * 삭제 확인 모달 열기
   */
  function handleDeleteOpen(cafe) {
    setDeleteError(null)
    setNotice('')
    setSelectedCafe(cafe)
  }

  /**
   * 삭제 확인 모달 닫기
   */
  function handleDeleteClose() {
    if (deletingRef.current) {
      return
    }

    setSelectedCafe(null)
    setDeleteError(null)
  }

  /**
   * 카페 삭제 요청
   */
  async function handleDeleteConfirm(cafeId) {
    if (!selectedCafe || deletingRef.current) {
      return
    }

    deletingRef.current = true

    setIsDeleting(true)
    setDeleteError(null)
    setNotice('')

    try {
      await deleteAdminCafe(cafeId)

      setSelectedCafe(null)

      setNotice(
        '카페 삭제가 완료되었습니다.',
      )

      // 통계 및 목록 갱신
      setSummaryRevision(
        (previous) => previous + 1,
      )

      setListRevision(
        (previous) => previous + 1,
      )
    } catch (error) {
      setDeleteError(error)
    } finally {
      deletingRef.current = false
      setIsDeleting(false)
    }
  }

  return (
    <div className="admin-cafe-page">
      {/* 페이지 헤더 */}
      <header className="admin-cafe-page__header">
        <div>
          <h1>공간 정보 관리</h1>

          <p>
            등록된 카페 및 공간 정보를
            조회하고 관리할 수 있습니다.
          </p>
        </div>

        <button
          type="button"
          className="admin-cafe-button admin-cafe-button--primary"
          onClick={handleCreate}
          disabled={isDeleting}
        >
          + 카페 등록
        </button>
      </header>

      {/* Mock 모드 안내 */}
      {isAdminCafeMockMode && (
        <div
          className="admin-cafe-page__mock-notice"
          role="note"
        >
          현재 Mock 데이터로 표시하고 있습니다.
          변경사항은 실제 데이터베이스에
          저장되지 않습니다.
        </div>
      )}

      {/* 처리 결과 안내 */}
      {notice && (
        <div
          className={`admin-cafe-page__notice${isWarningNotice ? ' admin-cafe-page__notice--warning' : ''}`}
          role={isWarningNotice ? 'alert' : 'status'}
        >
          <span>{notice}</span>

          <button
            type="button"
            aria-label="안내 메시지 닫기"
            onClick={() => setNotice('')}
          >
            ×
          </button>
        </div>
      )}

      {needsLogin && (
        <div className="admin-cafe-page__error" role="alert">
          <span>관리자 인증이 필요합니다.</span>
          <Link to="/admin/login" state={{ adminCafeReturnTo: '/admin/spaces' }}>다시 로그인</Link>
        </div>
      )}

      {/* 등록 현황 통계 */}
      <CafeSummaryCards
        summary={summary}
        isLoading={isSummaryLoading}
        isError={Boolean(summaryError)}
      />

      {/* 통계 조회 실패 */}
      {summaryError && (
        <div
          className="admin-cafe-page__error"
          role="alert"
        >
          <span>
            {getCafeErrorMessage(summaryError, '카페 현황을 불러오지 못했습니다.')}
          </span>

          <button
            type="button"
            className="admin-cafe-button admin-cafe-button--secondary"
            onClick={handleSummaryRetry}
          >
            다시 조회
          </button>
        </div>
      )}

      {/* 검색 및 필터 */}
      <CafeSearchFilter
        filters={filters}
        regions={REGION_OPTIONS}
        onChange={setFilters}
        onSearch={handleSearch}
        onReset={handleReset}
        isLoading={isBusy}
      />

      {/* 카페 목록 및 페이지네이션 */}
      <div className="admin-cafe-page__list">
        <CafeTable
          items={list.items}
          totalElements={list.totalElements}
          sort={query.sort}
          onSortChange={handleSortChange}
          onDetail={handleDetail}
          onEdit={handleEdit}
          onDelete={handleDeleteOpen}
          onRetry={handleListRetry}
          isLoading={isListLoading}
          error={listError}
          isFiltered={isFiltered}
        />

        {!listError && (
          <CafePagination
            page={query.page}
            size={query.size}
            totalElements={list.totalElements}
            totalPages={list.totalPages}
            onPageChange={handlePageChange}
            onSizeChange={handleSizeChange}
            isLoading={isBusy}
          />
        )}
      </div>

      {/* 삭제 확인 모달 */}
      <CafeDeleteModal
        cafe={selectedCafe}
        isDeleting={isDeleting}
        error={deleteError}
        onClose={handleDeleteClose}
        onConfirm={handleDeleteConfirm}
      />
    </div>
  )
}
