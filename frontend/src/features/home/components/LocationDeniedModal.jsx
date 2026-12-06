import { useState } from 'react'

const errorMessages = {
  denied: {
    title: '위치 권한이 허용되지 않았어요',
    description: '브라우저의 사이트 설정에서 위치 권한을 허용한 뒤 다시 시도해 주세요.',
  },
  unavailable: {
    title: '현재 위치를 확인할 수 없어요',
    description: '기기의 위치 정보를 가져오지 못했어요. 위치 서비스를 확인하고 다시 시도해 주세요.',
  },
  timeout: {
    title: '위치 확인 시간이 초과되었어요',
    description: '위치 정보를 확인하는 데 시간이 오래 걸리고 있어요. 잠시 후 다시 시도해 주세요.',
  },
  unsupported: {
    title: '이 브라우저에서는 위치 기능을 사용할 수 없어요',
    description: '현재 브라우저가 위치 정보를 지원하지 않아요. 다른 브라우저를 이용하거나 지역을 직접 검색해 주세요.',
  },
}

function LocationDeniedModal({
  regions,
  errorType = 'denied',
  onClose,
  onSearchRegion,
  onRetry,
}) {
  const [regionText, setRegionText] = useState('')
  const message = errorMessages[errorType] ?? errorMessages.denied

  const handleSubmit = (event) => {
    event.preventDefault()
    if (!regionText.trim()) return
    onSearchRegion(regionText.trim())
  }

  return (
    <div
      className="location-modal-backdrop"
      role="presentation"
      onMouseDown={(event) => {
        if (event.target === event.currentTarget) onClose()
      }}
    >
      <section
        className="location-modal"
        role="dialog"
        aria-modal="true"
        aria-labelledby="location-modal-title"
      >
        <button
          className="location-modal__close"
          type="button"
          onClick={onClose}
          aria-label="닫기"
        >
          ×
        </button>

        <div className="location-modal__icon" aria-hidden="true">⌖</div>

        <span className="location-modal__eyebrow">LOCATION ACCESS</span>
        <h2 id="location-modal-title">{message.title}</h2>
        <p className="location-modal__description">
          {message.description}
          <br />
          검색할 지역을 직접 입력해 공간을 찾아보세요.
        </p>

        <form className="location-modal__search" onSubmit={handleSubmit}>
          <span aria-hidden="true">⌕</span>
          <input
            value={regionText}
            onChange={(event) => setRegionText(event.target.value)}
            placeholder="지역명 또는 지하철역을 입력하세요"
            aria-label="지역명 또는 지하철역 검색"
          />
          <button type="submit" disabled={!regionText.trim()}>
            검색
          </button>
        </form>

        <div className="location-modal__regions">
          <strong>인기 탐색 지역</strong>
          <div>
            {regions.map((region) => (
              <button
                key={region}
                type="button"
                onClick={() => onSearchRegion(region)}
              >
                {region}
              </button>
            ))}
          </div>
        </div>

        <div className="location-modal__divider" />

        <button
          className="location-modal__retry"
          type="button"
          onClick={onRetry}
        >
          위치 정보 다시 확인하기
        </button>
        <button
          className="location-modal__default"
          type="button"
          onClick={() => onSearchRegion('서울')}
        >
          서울 중심으로 둘러보기
        </button>

        <p className="location-modal__notice">
          위치 권한을 허용하지 않아도 지역 검색으로 서비스를 이용할 수 있어요.
        </p>
      </section>
    </div>
  )
}

export default LocationDeniedModal
