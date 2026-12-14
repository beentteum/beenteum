
import {
  SEAT_OPTIONS,
} from '../utils/cafeFormConstants'

import {
  calculateSeatTotal,
} from '../utils/cafeFormUtils'

const MAX_SEAT_COUNT = 2147483647

/**
 * 좌석 입력값이 계산 가능한 상태인지 확인한다.
 */
function isCalculableSeatCount(value) {
  if (value == null || value === '') {
    return true
  }

  return (
    /^\d+$/.test(String(value)) &&
    Number.isSafeInteger(Number(value)) &&
    Number(value) <= MAX_SEAT_COUNT
  )
}

/**
 * 필드별 오류 메시지
 */
function FieldError({ id, message }) {
  if (!message) {
    return null
  }

  return (
    <p
      id={id}
      className="admin-cafe-form__field-error"
      role="alert"
    >
      {message}
    </p>
  )
}

/**
 * 관리자 카페 등록·수정 좌석 정보 입력 영역
 *
 * 좌석 수는 테이블 개수가 아닌
 * 실제 이용 가능한 인원수를 기준으로 한다.
 */
export default function CafeSeatInfoForm({
  form,
  errors = {},
  onChange,
  isSubmitting = false,
}) {
  const seatComposition =
    form.seatComposition ?? {}

  const seatValues = SEAT_OPTIONS.map(
    ({ key }) =>
      seatComposition[key] ?? '',
  )

  const canCalculate = seatValues.every(
    isCalculableSeatCount,
  )

  const hasCompleteComposition =
    seatValues.every(
      (value) => value !== '',
    )

  const compositionTotal = canCalculate
    ? calculateSeatTotal(seatComposition)
    : null

  const hasValidTotal =
    isCalculableSeatCount(form.seatCount) &&
    form.seatCount != null &&
    form.seatCount !== ''

  const seatCount = hasValidTotal
    ? Number(form.seatCount)
    : null

  const remainingSeats =
    seatCount !== null &&
    compositionTotal !== null
      ? seatCount - compositionTotal
      : null

  const canApplyTotal =
    hasCompleteComposition &&
    canCalculate &&
    compositionTotal !== null &&
    compositionTotal <= MAX_SEAT_COUNT

  /**
   * 전체 좌석 수 변경
   */
  function handleSeatCountChange(event) {
    onChange({
      ...form,
      seatCount: event.target.value,
    })
  }

  /**
   * 좌석 유형별 구성 변경
   */
  function handleCompositionChange(
    key,
    value,
  ) {
    onChange({
      ...form,
      seatComposition: {
        ...seatComposition,
        [key]: value,
      },
    })
  }

  /**
   * 좌석 구성 합계를 전체 좌석 수에 반영
   */
  function handleApplyTotal() {
    if (!canApplyTotal) {
      return
    }

    onChange({
      ...form,
      seatCount: String(compositionTotal),
    })
  }

  return (
    <section
      className="admin-cafe-form__section"
      aria-labelledby="admin-cafe-seat-title"
    >
      {/* 영역 제목 */}
      <header className="admin-cafe-form__section-header">
        <h2 id="admin-cafe-seat-title">
          좌석 정보
        </h2>

        <p>
          카페의 전체 좌석 수와
          좌석 유형별 구성 정보를 입력해 주세요.
        </p>
      </header>

      <fieldset
        className="admin-cafe-form__fieldset"
        disabled={isSubmitting}
      >
        {/* 전체 좌석 수 */}
        <div className="admin-cafe-form__field">
          <label htmlFor="admin-cafe-seat-count">
            전체 좌석 수
          </label>

          <div className="admin-cafe-seat__input">
            <input
              id="admin-cafe-seat-count"
              name="seatCount"
              type="number"
              min="0"
              max={MAX_SEAT_COUNT}
              step="1"
              value={form.seatCount ?? ''}
              onChange={handleSeatCountChange}
              placeholder="전체 좌석 수 입력"
              aria-invalid={Boolean(
                errors.seatCount,
              )}
              aria-describedby={
                errors.seatCount
                  ? 'admin-cafe-seat-count-error'
                  : undefined
              }
            />

            <span>석</span>
          </div>

          <FieldError
            id="admin-cafe-seat-count-error"
            message={errors.seatCount}
          />
        </div>

        {/* 좌석 유형별 구성 */}
        <div className="admin-cafe-seat__composition">
          <h3>좌석 구성</h3>

          <p className="admin-cafe-form__help">
            각 유형에 속하는 실제 좌석 수를
            입력해 주세요.
          </p>

          <div className="admin-cafe-form__grid">
            {SEAT_OPTIONS.map(
              ({ key, label }) => {
                const fieldId =
                  `admin-cafe-seat-${key}`

                const error =
                  errors[`seatComposition.${key}`]

                const errorId =
                  `${fieldId}-error`

                return (
                  <div
                    key={key}
                    className="admin-cafe-form__field"
                  >
                    <label htmlFor={fieldId}>
                      {label}
                    </label>

                    <div className="admin-cafe-seat__input">
                      <input
                        id={fieldId}
                        type="number"
                        min="0"
                        max={MAX_SEAT_COUNT}
                        step="1"
                        value={
                          seatComposition[key] ?? ''
                        }
                        placeholder="좌석 수 입력"
                        aria-invalid={Boolean(error)}
                        aria-describedby={
                          error
                            ? errorId
                            : undefined
                        }
                        onChange={(event) =>
                          handleCompositionChange(
                            key,
                            event.target.value,
                          )
                        }
                      />

                      <span>석</span>
                    </div>

                    <FieldError
                      id={errorId}
                      message={error}
                    />
                  </div>
                )
              },
            )}
          </div>
        </div>

        {/* 좌석 구성 합계 및 비율 */}
        <div className="admin-cafe-seat__summary">
          <div className="admin-cafe-seat__summary-header">
            <span>
              입력된 좌석 구성 합계
            </span>

            <strong>
              {compositionTotal === null
                ? '-'
                : `${compositionTotal.toLocaleString('ko-KR')}석`}
            </strong>
          </div>

          {/* 좌석 구성 비율 그래프 */}
          {canCalculate &&
            compositionTotal !== null &&
            compositionTotal > 0 && (
              <>
                <div
                  className="admin-cafe-seat__chart"
                  aria-label="입력된 좌석 구성 비율"
                >
                  {SEAT_OPTIONS.map(
                    ({ key, label }, index) => {
                      const count = Number(
                        seatComposition[key] || 0,
                      )

                      if (count === 0) {
                        return null
                      }

                      const percentage =
                        (count / compositionTotal) *
                        100

                      return (
                        <div
                          key={key}
                          className={
                            'admin-cafe-seat__chart-segment ' +
                            `admin-cafe-seat__chart-segment--${index + 1}`
                          }
                          style={{
                            width: `${percentage}%`,
                          }}
                          title={
                            `${label}: ${count}석 ` +
                            `(${percentage.toFixed(1)}%)`
                          }
                        />
                      )
                    },
                  )}
                </div>

                {/* 좌석 구성 범례 */}
                <div className="admin-cafe-seat__legend">
                  {SEAT_OPTIONS.map(
                    ({ key, label }, index) => {
                      const value =
                        seatComposition[key]

                      const hasValue =
                        value != null &&
                        value !== ''

                      const percentage = hasValue
                        ? (
                            Number(value) /
                            compositionTotal *
                            100
                          ).toFixed(1)
                        : null

                      return (
                        <div
                          key={key}
                          className="admin-cafe-seat__legend-item"
                        >
                          <span
                            className={
                              'admin-cafe-seat__legend-dot ' +
                              `admin-cafe-seat__chart-segment--${index + 1}`
                            }
                            aria-hidden="true"
                          />

                          <span>{label}</span>

                          <span>
                            {percentage === null
                              ? '미확인'
                              : `${percentage}%`}
                          </span>
                        </div>
                      )
                    },
                  )}
                </div>
              </>
            )}

          {/* 좌석 구성 합계 적용 */}
          <button
            type="button"
            className="admin-cafe-button admin-cafe-button--secondary admin-cafe-seat__apply"
            disabled={!canApplyTotal}
            onClick={handleApplyTotal}
          >
            좌석 구성 합계를 전체 좌석 수에 적용
          </button>

          {!hasCompleteComposition && (
            <p className="admin-cafe-form__help">
              모든 좌석 유형의 수량을 입력하면
              합계를 전체 좌석 수에 적용할 수 있습니다.
              해당 유형의 좌석이 없다면 0을 입력해 주세요.
            </p>
          )}

          {/* 좌석 구성 일치 여부 */}
          {remainingSeats !== null &&
            !errors.seatComposition &&
            !errors.seatCount && (
              <p
                className={
                  'admin-cafe-seat__result' +
                  (remainingSeats === 0
                    ? ' admin-cafe-seat__result--success'
                    : remainingSeats < 0
                      ? ' admin-cafe-seat__result--error'
                      : '')
                }
                role="status"
              >
                {remainingSeats === 0
                  ? '입력된 좌석 구성 합계가 전체 좌석 수와 일치합니다.'
                  : remainingSeats < 0
                    ? '좌석 구성 합계가 전체 좌석 수를 초과합니다.'
                    : `전체 좌석 수와 입력된 구성 합계의 차이: ${remainingSeats.toLocaleString('ko-KR')}석`}
              </p>
            )}

          <FieldError
            id="admin-cafe-seat-composition-error"
            message={errors.seatComposition}
          />
        </div>

        {/* 입력 기준 안내 */}
        <div className="admin-cafe-seat__notice">
          <p className="admin-cafe-form__help">
            좌석 수는 테이블 개수가 아닌
            실제 이용 가능한 인원수를 기준으로
            입력해 주세요.
          </p>

          <p className="admin-cafe-form__help">
            확인되지 않은 좌석 정보는
            비워 둘 수 있습니다.
          </p>
        </div>
      </fieldset>
    </section>
  )
}
