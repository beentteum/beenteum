import { formatCafeRegion } from '../utils/cafeRegion'
import {
  useEffect,
  useRef,
  useState,
} from 'react'

import {
  useNavigate,
  useParams,
} from 'react-router'

import CafeDeleteModal from '../components/CafeDeleteModal'

import {
  getAdminCafeDetail,
  deleteAdminCafe,
  isAdminCafeMockMode,
} from '../services/adminCafeApi'

import {
  WEEKDAY_OPTIONS,
  SEAT_OPTIONS,
  OUTLET_OPTIONS,
  WIFI_OPTIONS,
  NOISE_OPTIONS,
  VISIT_PURPOSE_OPTIONS,
} from '../utils/cafeFormConstants'

import {
  formatDate,
  formatSeatCount,
} from '../utils/formatters'

import {
  REGISTRATION_STATUS,
} from '../mocks/adminCafeMock'

import '../styles/adminCafe.css'

const EMPTY_TEXT = '정보 없음'

const STATUS_DISPLAY = {
  [REGISTRATION_STATUS.COMPLETED]: {
    label: '등록 완료',
    className: 'completed',
  },

  [REGISTRATION_STATUS.PENDING]: {
    label: '검토 중',
    className: 'pending',
  },

  [REGISTRATION_STATUS.NEEDS_UPDATE]: {
    label: '정보 보완 필요',
    className: 'needs-update',
  },
}

/**
 * 빈 값 표시 처리
 */
function displayValue(value) {
  if (
    value === null ||
    value === undefined ||
    value === ''
  ) {
    return EMPTY_TEXT
  }

  return String(value)
}

/**
 * 선택값에 해당하는 표시 이름 조회
 */
function getOptionLabel(options, value) {
  return options.find(
    (option) => option.value === value,
  )?.label ?? EMPTY_TEXT
}

/**
 * 상세 유형이 없는 기존 Boolean 데이터 표시
 */
function getFacilityLabel(
  options,
  type,
  available,
) {
  if (type) {
    return getOptionLabel(options, type)
  }

  if (available === true) {
    return '이용 가능 (상세 정보 없음)'
  }

  if (available === false) {
    return '이용 불가'
  }

  return EMPTY_TEXT
}

/**
 * 요일별 영업시간 표시
 */
function displayBusinessHours(value) {
  if (!value) {
    return EMPTY_TEXT
  }

  if (value === 'CLOSED') {
    return '정기 휴무'
  }

  const match =
    /^(\d{2}:\d{2})-(\d{2}:\d{2})$/.exec(
      value,
    )

  if (!match) {
    return displayValue(value)
  }

  const [, openTime, closeTime] = match

  return (
    `${openTime} ~ ${closeTime}` +
    (closeTime < openTime
      ? ' (익일 종료)'
      : '')
  )
}

/**
 * 상세 조회 오류 메시지
 */
function getDetailErrorMessage(error) {
  switch (error?.response?.status) {
    case 401:
      return '로그인이 필요한 서비스입니다.'

    case 403:
      return '카페 정보를 조회할 권한이 없습니다.'

    case 404:
      return '요청한 카페를 찾을 수 없습니다.'

    default:
      return '카페 정보를 불러오지 못했습니다. 다시 시도해 주세요.'
  }
}

/**
 * 상세 정보 공통 섹션
 */
function DetailSection({
  title,
  children,
}) {
  return (
    <section className="admin-cafe-detail__section">
      <header className="admin-cafe-detail__section-header">
        <h2>{title}</h2>
      </header>

      <div className="admin-cafe-detail__section-body">
        {children}
      </div>
    </section>
  )
}

/**
 * 상세 정보 공통 항목
 */
function DetailField({
  label,
  children,
}) {
  return (
    <div className="admin-cafe-detail__field">
      <dt>{label}</dt>
      <dd>{children}</dd>
    </div>
  )
}

/**
 * 등록 상태 표시
 */
function RegistrationStatus({
  status,
}) {
  const display = STATUS_DISPLAY[status] ?? {
    label: EMPTY_TEXT,
    className: 'unknown',
  }

  return (
    <span
      className={
        'admin-cafe-status ' +
        `admin-cafe-status--${display.className}`
      }
    >
      {display.label}
    </span>
  )
}

/**
 * 카페 기본 정보
 */
function BasicInfoSection({ cafe }) {
  return (
    <DetailSection title="기본 정보">
      <div className="admin-cafe-detail__identity">
        <h3>{cafe.name}</h3>

        <RegistrationStatus
          status={cafe.registrationStatus}
        />
      </div>

      <dl className="admin-cafe-detail__fields">
        <DetailField label="카페 ID">
          {displayValue(cafe.cafeId)}
        </DetailField>

        <DetailField label="연락처">
          {displayValue(cafe.phoneNumber)}
        </DetailField>

        <DetailField label="도로명 주소">
          {displayValue(cafe.roadAddress)}
        </DetailField>

        <DetailField label="지번 주소">
          {displayValue(cafe.address)}
        </DetailField>

        <DetailField label="상세 주소">
          {displayValue(cafe.detailAddress)}
        </DetailField>

        <DetailField label="지역">
          {displayValue(formatCafeRegion(cafe))}
        </DetailField>

        <DetailField label="위도">
          {displayValue(cafe.location?.lat)}
        </DetailField>

        <DetailField label="경도">
          {displayValue(cafe.location?.lng)}
        </DetailField>
      </dl>
    </DetailSection>
  )
}

/**
 * 요일별 영업시간
 */
function BusinessHoursSection({
  businessHours,
}) {
  return (
    <DetailSection title="영업시간">
      <dl className="admin-cafe-detail__fields">
        {WEEKDAY_OPTIONS.map(
          ({ value, label }) => (
            <DetailField
              key={value}
              label={label}
            >
              {displayBusinessHours(
                businessHours?.[value],
              )}
            </DetailField>
          ),
        )}
      </dl>
    </DetailSection>
  )
}

/**
 * 좌석 정보
 */
function SeatInfoSection({
  spaceInfo,
}) {
  const composition =
    spaceInfo?.seatComposition ?? {}

  const seatItems = SEAT_OPTIONS.map(
    ({ key, label }) => {
      const value = composition[key]

      return {
        key,
        label,
        count:
          Number.isInteger(value) &&
          value >= 0
            ? value
            : null,
      }
    },
  )

  const knownTotal = seatItems.reduce(
    (sum, item) =>
      sum + (item.count ?? 0),
    0,
  )

  const hasCompleteComposition =
    seatItems.every(
      (item) => item.count !== null,
    )

  return (
    <DetailSection title="좌석 정보">
      <div className="admin-cafe-detail__seat-total">
        <span>전체 좌석 수</span>

        <strong>
          {formatSeatCount(
            spaceInfo?.seatCount,
          )}
        </strong>
      </div>

      {knownTotal > 0 && (
        <>
          <p className="admin-cafe-form__help">
            확인된 좌석 구성 기준 비율
          </p>

          <div
            className="admin-cafe-seat__chart"
            aria-label="좌석 구성 비율"
          >
            {seatItems.map(
              (item, index) => {
                if (!item.count) {
                  return null
                }

                const percentage =
                  item.count /
                  knownTotal *
                  100

                return (
                  <div
                    key={item.key}
                    className={
                      'admin-cafe-seat__chart-segment ' +
                      `admin-cafe-seat__chart-segment--${index + 1}`
                    }
                    style={{
                      width: `${percentage}%`,
                    }}
                    title={
                      `${item.label}: ` +
                      `${percentage.toFixed(1)}%`
                    }
                  />
                )
              },
            )}
          </div>
        </>
      )}

      <div className="admin-cafe-detail__seat-grid">
        {seatItems.map(
          (item, index) => (
            <div
              key={item.key}
              className="admin-cafe-detail__seat-card"
            >
              <div className="admin-cafe-detail__seat-label">
                <span
                  className={
                    'admin-cafe-seat__legend-dot ' +
                    `admin-cafe-seat__chart-segment--${index + 1}`
                  }
                  aria-hidden="true"
                />

                {item.label}
              </div>

              <strong>
                {formatSeatCount(item.count)}
              </strong>

              <span>
                {item.count !== null &&
                  knownTotal > 0
                  ? `${(
                      item.count /
                      knownTotal *
                      100
                    ).toFixed(1)}%`
                  : '-'}
              </span>
            </div>
          ),
        )}
      </div>

      {!hasCompleteComposition && (
        <p className="admin-cafe-form__help">
          일부 좌석 구성 정보가
          확인되지 않았습니다.
        </p>
      )}
    </DetailSection>
  )
}

/**
 * 편의시설 및 공간 환경
 */
function FacilitySection({
  spaceInfo,
}) {
  const visitPurposes = Array.isArray(
    spaceInfo?.visitPurposes,
  )
    ? spaceInfo.visitPurposes
    : []

  return (
    <DetailSection title="편의시설 및 공간 환경">
      <dl className="admin-cafe-detail__fields">
        <DetailField label="콘센트">
          {getFacilityLabel(
            OUTLET_OPTIONS,
            spaceInfo?.outletType,
            spaceInfo?.outletAvailable,
          )}
        </DetailField>

        <DetailField label="Wi-Fi">
          {getFacilityLabel(
            WIFI_OPTIONS,
            spaceInfo?.wifiType,
            spaceInfo?.wifiAvailable,
          )}
        </DetailField>

        <DetailField label="소음 수준">
          {getOptionLabel(
            NOISE_OPTIONS,
            spaceInfo?.noiseLevel,
          )}
        </DetailField>

        <DetailField label="방문 목적">
          {visitPurposes.length > 0 ? (
            <div className="admin-cafe-detail__tags">
              {visitPurposes.map(
                (purpose) => (
                  <span
                    key={purpose}
                    className="admin-cafe-detail__tag"
                  >
                    {getOptionLabel(
                      VISIT_PURPOSE_OPTIONS,
                      purpose,
                    )}
                  </span>
                ),
              )}
            </div>
          ) : (
            Array.isArray(spaceInfo?.visitPurposes)
              ? '해당 목적 없음'
              : '정보 미등록'
          )}
        </DetailField>
      </dl>
    </DetailSection>
  )
}

/**
 * 카페 이미지
 */
function ImageSection({
  images = [],
}) {
  const [failedImages, setFailedImages] =
    useState([])

  const sortedImages = [...images].sort(
    (a, b) =>
      (a.sortOrder ?? 0) -
      (b.sortOrder ?? 0),
  )

  const mainImage = sortedImages.find(
    (image) => image.imageType === 'MAIN',
  )

  const additionalImages = sortedImages.filter(
    (image) =>
      image.imageType === 'ADDITIONAL',
  )

  function handleImageError(imageId) {
    setFailedImages(
      (previous) => [
        ...new Set([
          ...previous,
          imageId,
        ]),
      ],
    )
  }

  function renderImage(image, label) {
    const hasError =
      failedImages.includes(image.imageId)

    return (
      <figure
        key={image.imageId}
        className="admin-cafe-detail__image"
      >
        <div className="admin-cafe-detail__image-thumbnail">
          {image.imageUrl && !hasError ? (
            <img
              src={image.imageUrl}
              alt={label}
              loading="lazy"
              onError={() =>
                handleImageError(
                  image.imageId,
                )
              }
            />
          ) : (
            <div className="admin-cafe-image__placeholder">
              이미지를 표시할 수 없습니다.
            </div>
          )}
        </div>

        <figcaption>
          {image.originalFilename || label}
        </figcaption>
      </figure>
    )
  }

  return (
    <DetailSection title="카페 이미지">
      {sortedImages.length === 0 ? (
        <p className="admin-cafe-detail__empty">
          등록된 이미지가 없습니다.
        </p>
      ) : (
        <>
          <div className="admin-cafe-detail__image-group">
            <h3>대표 이미지</h3>

            {mainImage ? (
              <div className="admin-cafe-detail__main-image">
                {renderImage(
                  mainImage,
                  '카페 대표 이미지',
                )}
              </div>
            ) : (
              <p className="admin-cafe-detail__empty">
                등록된 대표 이미지가 없습니다.
              </p>
            )}
          </div>

          <div className="admin-cafe-detail__image-group">
            <h3>추가 이미지</h3>

            {additionalImages.length > 0 ? (
              <div className="admin-cafe-detail__image-grid">
                {additionalImages.map(
                  (image, index) =>
                    renderImage(
                      image,
                      `카페 추가 이미지 ${index + 1}`,
                    ),
                )}
              </div>
            ) : (
              <p className="admin-cafe-detail__empty">
                등록된 추가 이미지가 없습니다.
              </p>
            )}
          </div>
        </>
      )}
    </DetailSection>
  )
}

/**
 * 시스템 정보
 */
function SystemInfoSection({ cafe }) {
  return (
    <DetailSection title="시스템 정보">
      <dl className="admin-cafe-detail__fields">
        <DetailField label="정보 등록 상태">
          <RegistrationStatus
            status={cafe.registrationStatus}
          />
        </DetailField>

        <DetailField label="카페 운영 상태">
          {cafe.status === 'ACTIVE'
            ? '활성'
            : cafe.status === 'INACTIVE'
              ? '비활성'
              : EMPTY_TEXT}
        </DetailField>

        <DetailField label="최초 등록일">
          {formatDate(cafe.createdAt)}
        </DetailField>

        <DetailField label="최근 수정일">
          {formatDate(cafe.updatedAt)}
        </DetailField>
      </dl>
    </DetailSection>
  )
}

/**
 * 관리자 카페 상세 정보 페이지
 */
export default function AdminCafeDetailPage() {
  const navigate = useNavigate()
  const { cafeId } = useParams()

  const [detailResult, setDetailResult] =
    useState(null)

  const [revision, setRevision] =
    useState(0)

  const [selectedCafe, setSelectedCafe] =
    useState(null)

  const [isDeleting, setIsDeleting] =
    useState(false)

  const [deleteError, setDeleteError] =
    useState(null)

  const deletingRef = useRef(false)

  const isCurrentResult =
    detailResult?.cafeId === cafeId &&
    detailResult?.revision === revision

  const isLoading = !isCurrentResult

  const cafe = isCurrentResult
    ? detailResult.cafe
    : null

  const error = isCurrentResult
    ? detailResult.error
    : null

  /**
   * 카페 상세 정보 조회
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

  function handleRetry() {
    setRevision(
      (previous) => previous + 1,
    )
  }

  function handleBack() {
    navigate('/admin/spaces')
  }

  function handleEdit() {
    navigate(
      `/admin/spaces/${encodeURIComponent(cafeId)}/edit`,
    )
  }

  function handleDeleteOpen() {
    setDeleteError(null)
    setSelectedCafe(cafe)
  }

  function handleDeleteClose() {
    if (deletingRef.current) {
      return
    }

    setSelectedCafe(null)
    setDeleteError(null)
  }

  /**
   * 카페 삭제
   */
  async function handleDeleteConfirm(
    targetCafeId,
  ) {
    if (
      !selectedCafe ||
      deletingRef.current ||
      String(targetCafeId) !== String(cafeId)
    ) {
      return
    }

    deletingRef.current = true
    setIsDeleting(true)
    setDeleteError(null)

    try {
      await deleteAdminCafe(targetCafeId)

      setSelectedCafe(null)

      navigate('/admin/spaces', {
        replace: true,
        state: {
          notice:
            '카페 삭제가 완료되었습니다.',
        },
      })
    } catch (error) {
      setDeleteError(error)
    } finally {
      deletingRef.current = false
      setIsDeleting(false)
    }
  }

  return (
    <div className="admin-cafe-page admin-cafe-page--detail">
      {/* 현재 페이지 경로 */}
      <nav
        className="admin-cafe-breadcrumb"
        aria-label="현재 페이지 위치"
      >
        <span>공간 정보 관리</span>
        <span aria-hidden="true">/</span>
        <span aria-current="page">
          카페 상세 정보
        </span>
      </nav>

      {/* 페이지 헤더 */}
      <header className="admin-cafe-page__header">
        <div>
          <h1>카페 상세 정보</h1>

          <p>
            등록된 카페 및 공간의
            상세 정보를 확인합니다.
          </p>
        </div>

        <div className="admin-cafe-detail__header-actions">
          <button
            type="button"
            className="admin-cafe-button admin-cafe-button--secondary"
            onClick={handleBack}
            disabled={isDeleting}
          >
            목록
          </button>

          {cafe && (
            <button
              type="button"
              className="admin-cafe-button admin-cafe-button--primary"
              onClick={handleEdit}
              disabled={isDeleting}
            >
              정보 수정
            </button>
          )}
        </div>
      </header>

      {/* Mock 모드 안내 */}
      {isAdminCafeMockMode && (
        <div
          className="admin-cafe-page__mock-notice"
          role="note"
        >
          현재 Mock 데이터로 표시하고
          있습니다.
          변경사항은 실제 데이터베이스에
          저장되지 않습니다.
        </div>
      )}

      {/* 조회 중 */}
      {isLoading ? (
        <section
          className="admin-cafe-page__state"
          role="status"
          aria-busy="true"
        >
          카페 정보를 불러오는 중입니다.
        </section>
      ) : error || !cafe ? (
        /* 조회 실패 */
        <section className="admin-cafe-page__state">
          <div role="alert">
            <h2>카페 정보 조회 실패</h2>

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
              onClick={handleBack}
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
        /* 상세 정보 */
        <div className="admin-cafe-detail">
          <BasicInfoSection cafe={cafe} />

          <BusinessHoursSection
            businessHours={
              cafe.spaceInfo?.businessHours
            }
          />

          <SeatInfoSection
            spaceInfo={cafe.spaceInfo}
          />

          <FacilitySection
            spaceInfo={cafe.spaceInfo}
          />

          <ImageSection
            key={`${cafeId}-${revision}`}
            images={cafe.images ?? []}
          />

          <SystemInfoSection cafe={cafe} />

          {/* 하단 관리 버튼 */}
          <footer className="admin-cafe-detail__actions">
            <button
              type="button"
              className="admin-cafe-button admin-cafe-button--danger"
              onClick={handleDeleteOpen}
              disabled={isDeleting}
            >
              카페 삭제
            </button>

            <div className="admin-cafe-detail__actions-right">
              <button
                type="button"
                className="admin-cafe-button admin-cafe-button--secondary"
                onClick={handleBack}
                disabled={isDeleting}
              >
                목록으로
              </button>

              <button
                type="button"
                className="admin-cafe-button admin-cafe-button--primary"
                onClick={handleEdit}
                disabled={isDeleting}
              >
                정보 수정
              </button>
            </div>
          </footer>
        </div>
      )}

      {/* 기존 삭제 확인 모달 재사용 */}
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
