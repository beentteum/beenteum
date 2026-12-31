import {
  OUTLET_OPTIONS,
  WIFI_OPTIONS,
  NOISE_OPTIONS,
  VISIT_PURPOSE_OPTIONS,
} from '../utils/cafeFormConstants'

const UNKNOWN_OPTION = {
  value: '',
  label: '미확인',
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
 * 편의시설 단일 선택 공통 컴포넌트
 */
function FacilityRadioGroup({
  name,
  label,
  value,
  options,
  error,
  onChange,
}) {
  const errorId =
    `admin-cafe-facility-${name}-error`

  return (
    <fieldset
      className="admin-cafe-facility__group"
      aria-invalid={Boolean(error)}
      aria-describedby={
        error ? errorId : undefined
      }
    >
      <legend className="admin-cafe-facility__label">
        {label}
      </legend>

      <div className="admin-cafe-facility__options">
        {options.map((option) => (
          <label
            key={option.value}
            className={
              'admin-cafe-facility__option' +
              (value === option.value
                ? ' admin-cafe-facility__option--selected'
                : '')
            }
          >
            <input
              type="radio"
              name={name}
              value={option.value}
              checked={value === option.value}
              onChange={(event) =>
                onChange(
                  name,
                  event.target.value,
                )
              }
            />

            <span>
              {option.label}
            </span>
          </label>
        ))}
      </div>

      <FieldError
        id={errorId}
        message={error}
      />
    </fieldset>
  )
}

/**
 * 관리자 카페 등록·수정
 * 편의시설 및 공간 환경 입력 영역
 *
 * 콘센트, Wi-Fi, 소음 수준은 단일 선택,
 * 방문 목적은 복수 선택 방식으로 관리한다.
 */
export default function CafeFacilityForm({
  form,
  errors = {},
  onChange,
  isSubmitting = false,
}) {
  const visitPurposes = Array.isArray(
    form.visitPurposes,
  )
    ? form.visitPurposes
    : []

  /**
   * 편의시설 단일 선택값 변경
   */
  function handleFacilityChange(
    name,
    value,
  ) {
    onChange({
      ...form,
      [name]: value,
    })
  }

  /**
   * 방문 목적 복수 선택 처리
   */
  function handlePurposeChange(
    purpose,
    checked,
  ) {
    const nextPurposes = checked
      ? [
          ...new Set([
            ...visitPurposes,
            purpose,
          ]),
        ]
      : visitPurposes.filter(
          (value) => value !== purpose,
        )

    onChange({
      ...form,
      visitPurposes: nextPurposes,
    })
  }

  return (
    <section
      className="admin-cafe-form__section"
      aria-labelledby="admin-cafe-facility-title"
    >
      {/* 영역 제목 */}
      <header className="admin-cafe-form__section-header">
        <h2 id="admin-cafe-facility-title">
          편의시설 및 공간 특성
        </h2>
      </header>

      <fieldset
        className="admin-cafe-form__fieldset"
        disabled={isSubmitting}
      >
        <div className="admin-cafe-facility">
          <div className="admin-cafe-facility__column">
          <p className="admin-cafe-facility__caption">01 / 편의시설 구성</p>
          {/* 콘센트 이용 환경 */}
          <FacilityRadioGroup
            name="outletType"
            label="콘센트 유무"
            value={form.outletType ?? ''}
            options={[
              ...OUTLET_OPTIONS,
              UNKNOWN_OPTION,
            ]}
            error={errors.outletType}
            onChange={handleFacilityChange}
          />

          {/* Wi-Fi 이용 환경 */}
          <FacilityRadioGroup
            name="wifiType"
            label="Wi-Fi 제공 여부"
            value={form.wifiType ?? ''}
            options={[
              ...WIFI_OPTIONS,
              UNKNOWN_OPTION,
            ]}
            error={errors.wifiType}
            onChange={handleFacilityChange}
          />

          </div>

          <div className="admin-cafe-facility__column">
          <p className="admin-cafe-facility__caption">02 / 환경 및 분위기</p>

          {/* 소음 수준 */}
          <FacilityRadioGroup
            name="noiseLevel"
            label="소음 수준"
            value={form.noiseLevel ?? ''}
            options={NOISE_OPTIONS}
            error={errors.noiseLevel}
            onChange={handleFacilityChange}
          />

          {/* 방문 목적 */}
          <fieldset
            className="admin-cafe-facility__group"
            aria-invalid={Boolean(
              errors.visitPurposes,
            )}
            aria-describedby={
              errors.visitPurposes
                ? 'admin-cafe-purpose-error'
                : undefined
            }
          >
            <legend className="admin-cafe-facility__label">
              방문 목적 (다중 선택)
            </legend>

            <div className="admin-cafe-facility__purposes">
              {VISIT_PURPOSE_OPTIONS.map(
                ({ value, label }) => {
                  const isSelected =
                    visitPurposes.includes(
                      value,
                    )

                  return (
                    <label
                      key={value}
                      className={
                        'admin-cafe-facility__purpose' +
                        (isSelected
                          ? ' admin-cafe-facility__purpose--selected'
                          : '')
                      }
                    >
                      <input
                        type="checkbox"
                        name="visitPurposes"
                        value={value}
                        checked={isSelected}
                        onChange={(event) =>
                          handlePurposeChange(
                            value,
                            event.target.checked,
                          )
                        }
                      />

                      <span>
                        {label}
                      </span>
                    </label>
                  )
                },
              )}
            </div>

            <div className="admin-cafe-facility__states">
              <button
                type="button"
                className="admin-cafe-button admin-cafe-button--secondary"
                aria-pressed={form.visitPurposes == null}
                onClick={() => onChange({ ...form, visitPurposes: null })}
              >
                정보 미등록
              </button>
              <button
                type="button"
                className="admin-cafe-button admin-cafe-button--secondary"
                aria-pressed={Array.isArray(form.visitPurposes) && visitPurposes.length === 0}
                onClick={() => onChange({ ...form, visitPurposes: [] })}
              >
                해당 목적 없음
              </button>
            </div>

            <FieldError
              id="admin-cafe-purpose-error"
              message={errors.visitPurposes}
            />
          </fieldset>

          </div>
        </div>
      </fieldset>
    </section>
  )
}
