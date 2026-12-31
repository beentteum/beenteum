
import {
  WEEKDAY_OPTIONS,
} from '../utils/cafeFormConstants'

const WEEKDAYS = [
  'mon',
  'tue',
  'wed',
  'thu',
  'fri',
]

const EMPTY_HOURS = {
  openTime: '',
  closeTime: '',
  isClosed: false,
}

/**
 * 관리자 카페 등록·수정 영업시간 입력 영역
 *
 * 요일별 영업시간 및 정기 휴무일을 관리한다.
 * Form 상태는 부모 컴포넌트에서 관리한다.
 */
export default function CafeBusinessHoursForm({
  form,
  errors = {},
  onChange,
  isSubmitting = false,
}) {
  const businessHours = form.businessHours ?? {}

  /**
   * 요일별 영업시간 변경
   */
  function handleTimeChange(
    day,
    field,
    value,
  ) {
    onChange({
      ...form,
      businessHours: {
        ...businessHours,
        [day]: {
          ...EMPTY_HOURS,
          ...businessHours[day],
          [field]: value,
        },
      },
    })
  }

  /**
   * 정기 휴무 변경
   *
   * 휴무 선택 시 시간 입력을 비활성화한다.
   * 휴무를 해제하면 기존 입력 시간을 복원한다.
   */
  function handleClosedChange(day, checked) {
    onChange({
      ...form,
      businessHours: {
        ...businessHours,
        [day]: {
          ...EMPTY_HOURS,
          ...businessHours[day],
          isClosed: checked,
        },
      },
    })
  }

  /**
   * 월요일 영업시간을 선택한 요일에 적용
   */
  function applyMondayHours(days) {
    const mondayHours = {
      ...EMPTY_HOURS,
      ...businessHours.mon,
    }

    const nextBusinessHours = {
      ...businessHours,
    }

    for (const day of days) {
      nextBusinessHours[day] = {
        ...mondayHours,
      }
    }

    onChange({
      ...form,
      businessHours: nextBusinessHours,
    })
  }

  /**
   * 평일 동일 적용
   */
  function handleApplyWeekdays() {
    applyMondayHours(WEEKDAYS)
  }

  /**
   * 전체 요일 동일 적용
   */
  function handleApplyAllDays() {
    applyMondayHours(
      WEEKDAY_OPTIONS.map(
        ({ value }) => value,
      ),
    )
  }

  const mondayHours =
    businessHours.mon ?? EMPTY_HOURS

  const canApplyMondayHours =
    mondayHours.isClosed ||
    Boolean(
      mondayHours.openTime &&
      mondayHours.closeTime &&
      !errors['businessHours.mon'],
    )

  return (
    <section
      className="admin-cafe-form__section"
      aria-labelledby="admin-cafe-hours-title"
    >
      {/* 영역 제목 */}
      <header className="admin-cafe-form__section-header">
        <h2 id="admin-cafe-hours-title">
          영업 정보
        </h2>

        <p>요일별 영업시간 및 정기 휴무일을 설정합니다.</p>
      </header>

      <fieldset
        className="admin-cafe-form__fieldset"
        disabled={isSubmitting}
      >
        {/* 영업시간 일괄 적용 */}
        <div className="admin-cafe-hours__toolbar">
          <div className="admin-cafe-hours__actions">
            <button
              type="button"
              className="admin-cafe-button admin-cafe-button--secondary"
              onClick={handleApplyWeekdays}
              disabled={!canApplyMondayHours}
            >
              월요일 시간 평일 적용
            </button>

            <button
              type="button"
              className="admin-cafe-button admin-cafe-button--secondary"
              onClick={handleApplyAllDays}
              disabled={!canApplyMondayHours}
            >
              전체 요일 적용
            </button>
          </div>
        </div>

        {/* 요일별 영업시간 */}
        <div className="admin-cafe-hours__scroll">
          <table className="admin-cafe-hours__table">
            <tbody>
              {WEEKDAY_OPTIONS.map(
                ({ value: day, label }) => {
                  const hours =
                    businessHours[day] ??
                    EMPTY_HOURS

                  const error =
                    errors[`businessHours.${day}`]

                  const errorId =
                    `admin-cafe-hours-${day}-error`

                  const isOvernight =
                    !hours.isClosed &&
                    Boolean(hours.openTime) &&
                    Boolean(hours.closeTime) &&
                    hours.closeTime < hours.openTime

                  return (
                    <tr
                      key={day}
                      className={
                        hours.isClosed
                          ? 'admin-cafe-hours__row--closed'
                          : undefined
                      }
                    >
                      {/* 요일 */}
                      <th scope="row">
                        {label}
                      </th>

                      {/* 시작 시간 */}
                      <td>
                        <input
                          type="time"
                          step="60"
                          value={hours.openTime}
                          disabled={hours.isClosed}
                          aria-label={`${label} 영업 시작 시간`}
                          aria-invalid={Boolean(error)}
                          aria-describedby={
                            error
                              ? errorId
                              : undefined
                          }
                          onChange={(event) =>
                            handleTimeChange(
                              day,
                              'openTime',
                              event.target.value,
                            )
                          }
                        />
                      </td>

                      {/* 종료 시간 */}
                      <td>
                        <div className="admin-cafe-hours__end">
                          <input
                            type="time"
                            step="60"
                            value={hours.closeTime}
                            disabled={hours.isClosed}
                            aria-label={`${label} 영업 종료 시간`}
                            aria-invalid={Boolean(error)}
                            aria-describedby={
                              error
                                ? errorId
                                : undefined
                            }
                            onChange={(event) =>
                              handleTimeChange(
                                day,
                                'closeTime',
                                event.target.value,
                              )
                            }
                          />

                          {isOvernight && (
                            <span className="admin-cafe-hours__overnight">
                              익일 종료
                            </span>
                          )}
                        </div>

                        {error && (
                          <p
                            id={errorId}
                            className="admin-cafe-form__field-error"
                            role="alert"
                          >
                            {error}
                          </p>
                        )}
                      </td>

                      {/* 정기 휴무 */}
                      <td>
                        <label className="admin-cafe-hours__closed">
                          <input
                            type="checkbox"
                            checked={hours.isClosed}
                            aria-label={`${label} 정기 휴무`}
                            onChange={(event) =>
                              handleClosedChange(
                                day,
                                event.target.checked,
                              )
                            }
                          />

                          <span>정기 휴무</span>
                        </label>
                      </td>
                    </tr>
                  )
                },
              )}
            </tbody>
          </table>
        </div>

      </fieldset>
    </section>
  )
}