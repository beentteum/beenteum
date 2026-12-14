import {
  INPUT_LIMITS,
} from '../utils/cafeFormConstants'

import { deriveCafeRegion, formatCafeRegion } from '../utils/cafeRegion'

/**
 * 관리자 카페 등록·수정 기본 정보 입력 영역
 *
 * Form 상태는 부모 컴포넌트에서 관리한다.
 * 주소 검색 API 연동 전에는 직접 입력 방식을 사용한다.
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

export default function CafeBasicInfoForm({
  form,
  errors = {},
  onChange,
  isSubmitting = false,
}) {
  const addressError = errors.address

  const latitudeError =
    errors['location.lat'] || errors.location

  const longitudeError =
    errors['location.lng'] || errors.location

  function handleChange(event) {
    const { name, value } = event.target

    onChange({
      ...form,
      [name]: value,
    })
  }

  function handleLocationChange(event) {
    const { name, value } = event.target

    onChange({
      ...form,
      location: {
        ...form.location,
        [name]: value,
      },
    })
  }

  return (
    <section
      className="admin-cafe-form__section"
      aria-labelledby="admin-cafe-basic-title"
    >
      {/* 영역 제목 */}
      <header className="admin-cafe-form__section-header">
        <h2 id="admin-cafe-basic-title">
          기본 정보
        </h2>

        <p>
          카페의 기본 정보와 위치를
          입력해 주세요.
        </p>
      </header>

      <fieldset
        className="admin-cafe-form__fieldset"
        disabled={isSubmitting}
      >
        <div className="admin-cafe-form__grid">
          {/* 카페명 */}
          <div className="admin-cafe-form__field">
            <label htmlFor="admin-cafe-name">
              카페명
              <span className="admin-cafe-form__required">
                {' '}*
              </span>
            </label>

            <input
              id="admin-cafe-name"
              name="name"
              type="text"
              value={form.name}
              onChange={handleChange}
              maxLength={INPUT_LIMITS.CAFE_NAME}
              placeholder="카페명을 입력해 주세요."
              required
              aria-invalid={Boolean(errors.name)}
              aria-describedby={
                errors.name
                  ? 'admin-cafe-name-error'
                  : undefined
              }
            />

            <FieldError
              id="admin-cafe-name-error"
              message={errors.name}
            />
          </div>

          {/* 연락처 */}
          <div className="admin-cafe-form__field">
            <label htmlFor="admin-cafe-phone">
              연락처
            </label>

            <input
              id="admin-cafe-phone"
              name="phoneNumber"
              type="tel"
              value={form.phoneNumber}
              onChange={handleChange}
              placeholder="02-1234-5678"
              aria-invalid={Boolean(
                errors.phoneNumber,
              )}
              aria-describedby={
                errors.phoneNumber
                  ? 'admin-cafe-phone-error'
                  : undefined
              }
            />

            <FieldError
              id="admin-cafe-phone-error"
              message={errors.phoneNumber}
            />
          </div>

          {/* 기본 주소 */}
          <div className="admin-cafe-form__field admin-cafe-form__field--full">
            <label htmlFor="admin-cafe-road-address">
              기본 주소
              <span className="admin-cafe-form__required">
                {' '}*
              </span>
            </label>

            <div className="admin-cafe-form__address-row">
              <input
                id="admin-cafe-road-address"
                name="roadAddress"
                type="text"
                value={form.roadAddress}
                onChange={handleChange}
                placeholder="도로명 주소를 입력해 주세요."
                aria-invalid={Boolean(addressError)}
                aria-describedby={
                  addressError
                    ? 'admin-cafe-address-error'
                    : undefined
                }
              />

              <button
                type="button"
                className="admin-cafe-button admin-cafe-button--secondary"
                disabled
                title="주소 검색 API 연동 예정"
              >
                주소 검색
              </button>
            </div>

            <p className="admin-cafe-form__help">
              주소 검색 기능 연동 전에는
              주소를 직접 입력해 주세요.
            </p>

            <FieldError
              id="admin-cafe-address-error"
              message={addressError}
            />
          </div>

          {/* 지번 주소 */}
          <div className="admin-cafe-form__field admin-cafe-form__field--full">
            <label htmlFor="admin-cafe-address">
              지번 주소
            </label>

            <input
              id="admin-cafe-address"
              name="address"
              type="text"
              value={form.address}
              onChange={handleChange}
              placeholder="지번 주소를 입력해 주세요."
              aria-invalid={Boolean(addressError)}
              aria-describedby={
                addressError
                  ? 'admin-cafe-address-error'
                  : undefined
              }
            />
          </div>

          {/* 상세 주소 */}
          <div className="admin-cafe-form__field admin-cafe-form__field--full">
            <label htmlFor="admin-cafe-detail-address">
              상세 주소
            </label>

            <input
              id="admin-cafe-detail-address"
              name="detailAddress"
              type="text"
              value={form.detailAddress}
              onChange={handleChange}
              placeholder="층수, 호수 등 상세 주소 입력"
            />
          </div>
        </div>

        {/* 위치 정보: 개발용 임시 입력 영역 */}
        <div className="admin-cafe-form__location">
          <header className="admin-cafe-form__location-header">
            <h3>위치 정보</h3>

            <span className="admin-cafe-form__dev-label">
              개발용
            </span>
          </header>

          <p className="admin-cafe-form__help">
            주소 검색 API 연동 전에는 좌표를 직접 입력합니다. 지역은 저장 시 DB에서 주소를 기반으로 산정합니다.
          </p>

          <div className="admin-cafe-form__grid">
            {/* 지역 */}
            <div className="admin-cafe-form__field admin-cafe-form__field--full">
              <label htmlFor="admin-cafe-form-region">
                지역
              </label>

              <input
                id="admin-cafe-form-region"
                name="region"
                type="text"
                value={formatCafeRegion(deriveCafeRegion(form.roadAddress, form.address))}
                readOnly
                placeholder="지역 확인 불가"
              />

              <p className="admin-cafe-form__help">
                주소 기반 미리보기입니다. 최종 지역은 저장 후 서버에서 확인할 수 있습니다.
              </p>
            </div>

            {/* 위도 */}
            <div className="admin-cafe-form__field">
              <label htmlFor="admin-cafe-lat">
                위도
                <span className="admin-cafe-form__required">
                  {' '}*
                </span>
              </label>

              <input
                id="admin-cafe-lat"
                name="lat"
                type="number"
                step="any"
                min="-90"
                max="90"
                value={form.location?.lat ?? ''}
                onChange={handleLocationChange}
                placeholder="37.561"
                required
                aria-invalid={Boolean(latitudeError)}
                aria-describedby={
                  latitudeError
                    ? 'admin-cafe-lat-error'
                    : undefined
                }
              />

              <FieldError
                id="admin-cafe-lat-error"
                message={latitudeError}
              />
            </div>

            {/* 경도 */}
            <div className="admin-cafe-form__field">
              <label htmlFor="admin-cafe-lng">
                경도
                <span className="admin-cafe-form__required">
                  {' '}*
                </span>
              </label>

              <input
                id="admin-cafe-lng"
                name="lng"
                type="number"
                step="any"
                min="-180"
                max="180"
                value={form.location?.lng ?? ''}
                onChange={handleLocationChange}
                placeholder="127.037"
                required
                aria-invalid={Boolean(longitudeError)}
                aria-describedby={
                  longitudeError
                    ? 'admin-cafe-lng-error'
                    : undefined
                }
              />

              <FieldError
                id="admin-cafe-lng-error"
                message={longitudeError}
              />
            </div>
          </div>
        </div>
      </fieldset>
    </section>
  )
}
