
import {
  useEffect,
  useState,
} from 'react'

import {
  useNavigate,
  useParams,
} from 'react-router'

import CafeForm from '../components/CafeForm'

import {
  getAdminCafeDetail,
  updateAdminCafe,
  isAdminCafeMockMode,
} from '../services/adminCafeApi'

import {
  getCafeSaveNotice,
} from '../services/adminCafeImageApi'

import {
  mapCafeDetailToForm,
} from '../utils/cafeFormUtils'

import '../styles/adminCafe.css'

/**
 * 카페 상세 정보 조회 오류 메시지
 */
function getDetailErrorMessage(error) {
  const status =
    error?.response?.status

  switch (status) {
    case 401:
      return '로그인이 필요한 서비스입니다.'

    case 403:
      return '카페 정보를 수정할 권한이 없습니다.'

    case 404:
      return '요청한 카페를 찾을 수 없습니다.'

    default:
      return '카페 정보를 불러오지 못했습니다. 다시 시도해 주세요.'
  }
}

/**
 * 관리자 카페 정보 수정 페이지
 */
export default function AdminCafeEditPage() {
  const navigate = useNavigate()

  const { cafeId } = useParams()

  const [detailResult, setDetailResult] =
    useState(null)

  const [revision, setRevision] =
    useState(0)

  const isCurrentResult =
    detailResult?.cafeId === cafeId &&
    detailResult?.revision === revision

  const isLoading =
    !isCurrentResult

  const cafe = isCurrentResult
    ? detailResult.cafe
    : null

  const error = isCurrentResult
    ? detailResult.error
    : null

  /**
   * 기존 카페 상세 정보 조회
   */
  useEffect(() => {
    let cancelled = false

    async function loadCafeDetail() {
      try {
        const result =
          await getAdminCafeDetail(cafeId)

        if (!cancelled) {
          setDetailResult({
            cafeId,
            revision,
            cafe: result,
            error: null,
          })
        }
      } catch (error) {
        if (!cancelled) {
          setDetailResult({
            cafeId,
            revision,
            cafe: null,
            error,
          })
        }
      }
    }

    loadCafeDetail()

    return () => {
      cancelled = true
    }
  }, [cafeId, revision])

  /**
   * 카페 상세 정보 재조회
   */
  function handleRetry() {
    setRevision(
      (previous) => previous + 1,
    )
  }

  /**
   * 카페 정보 수정 및 신규 이미지 등록
   */
  async function handleUpdate(payload) {
    const result =
      await updateAdminCafe(
        cafeId,
        payload,
      )

    const notice =
      getCafeSaveNotice(
        result,
        '카페 정보 수정이 완료되었습니다.',
      )

    navigate('/admin/spaces', {
      replace: true,

      state: {
        notice,
      },
    })
  }

  /**
   * 수정 취소
   */
  function handleCancel() {
    navigate('/admin/spaces')
  }

  return (
    <div className="admin-cafe-page admin-cafe-page--edit">
      {/* 현재 페이지 경로 */}
      <nav
        className="admin-cafe-breadcrumb"
        aria-label="현재 페이지 위치"
      >
        <span>
          공간 정보 관리
        </span>

        <span aria-hidden="true">
          /
        </span>

        <span aria-current="page">
          카페 정보 수정
        </span>
      </nav>

      {/* 페이지 헤더 */}
      <header className="admin-cafe-page__header">
        <div>
          <h1>
            카페 정보 수정
          </h1>

          <p>
            등록된 카페의 기본 정보 및
            공간 정보를 수정합니다.
          </p>
        </div>
      </header>

      {/* Mock 모드 안내 */}
      {isAdminCafeMockMode && (
        <div
          className="admin-cafe-page__mock-notice"
          role="note"
        >
          현재 Mock 모드입니다.
          수정한 카페 정보는 실제
          데이터베이스에 저장되지 않습니다.
        </div>
      )}

      {/* 상세 정보 조회 중 */}
      {isLoading ? (
        <section
          className="admin-cafe-page__state"
          role="status"
          aria-busy="true"
        >
          <p>
            카페 정보를 불러오는 중입니다.
          </p>
        </section>
      ) : error || !cafe ? (
        <section className="admin-cafe-page__state">
          <div role="alert">
            <h2>
              카페 정보 조회 실패
            </h2>

            <p>
              {error
                ? getDetailErrorMessage(error)
                : '요청한 카페 정보를 찾을 수 없습니다.'}
            </p>
          </div>

          <div className="admin-cafe-page__state-actions">
            <button
              type="button"
              className="admin-cafe-button admin-cafe-button--secondary"
              onClick={handleCancel}
            >
              목록으로 돌아가기
            </button>

            {error &&
              ![401, 403, 404].includes(
                error?.response?.status,
              ) && (
                <button
                  type="button"
                  className="admin-cafe-button admin-cafe-button--primary"
                  onClick={handleRetry}
                >
                  다시 조회
                </button>
              )}
          </div>
        </section>
      ) : (
        <>
          <div className="admin-cafe-edit__target">
            <span>
              수정 대상 카페
            </span>

            <strong>
              {cafe.name}
            </strong>

            <span>
              카페 ID: {cafe.cafeId}
            </span>
          </div>

          <CafeForm
            key={`${cafeId}-${revision}`}
            mode="edit"
            initialValues={
              mapCafeDetailToForm(cafe)
            }
            onSubmit={handleUpdate}
            onCancel={handleCancel}
          />
        </>
      )}
    </div>
  )
}
