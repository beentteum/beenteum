import { useState } from 'react'
import { apiClient } from '../../../shared/api/client'
import LocationDeniedModal from '../components/LocationDeniedModal'
import '../styles/home.css'

const purposes = [
  { label: '내 주변 공간', icon: '⌖' },
  { label: '좌석 여유', icon: '●' },
  { label: '콘센트', icon: 'ϟ' },
  { label: '조용한 곳', icon: '♧' },
  { label: '공부', icon: '▣' },
  { label: '업무', icon: '▤' },
  { label: '대화', icon: '♧' },
  { label: '휴식', icon: '☕' },
]

const guideItems = [
  { number: '01', title: '목적 선택', description: '공부, 업무, 대화 등 목적과 조건에 맞춰 빠르게 필터링' },
  { number: '02', title: '공간 비교', description: '실시간 좌석 정보, 콘센트 비율, 소음도를 한눈에 확인' },
  { number: '03', title: '공간 방문', description: '지도 기반으로 원하는 카페를 찾아 편리하게 도착' },
  { number: '04', title: '상태 제보', description: '방문 후 좌석 상태와 실제 체감 정보를 제보하고 리워드 포인트 적립' },
]

const regions = ['강남역', '홍대입구역', '신촌역', '성수동', '종로/광화문', '판교역']

function HomePage() {
  const [selectedPurpose, setSelectedPurpose] = useState('내 주변 공간')
  const [searchText, setSearchText] = useState('')
  const [showLocationDenied, setShowLocationDenied] = useState(false)
  const [locationErrorType, setLocationErrorType] = useState('denied')
  const [cafes, setCafes] = useState([])
  const [isLoading, setIsLoading] = useState(false)
  const [searchError, setSearchError] = useState('')
  const [hasSearched, setHasSearched] = useState(false)

  const loadCafes = async (params) => {
    setIsLoading(true)
    setSearchError('')
    setHasSearched(true)

    try {
      const response = await apiClient.get('/api/cafes', { params })
      const items = response.data?.data?.items
      setCafes(Array.isArray(items) ? items : [])
    } catch (error) {
      console.error('카페 조회 실패:', error)
      setCafes([])
      setSearchError('카페 정보를 불러오지 못했습니다. 잠시 후 다시 시도해 주세요.')
    } finally {
      setIsLoading(false)
    }
  }

  const handleLocationSearch = () => {
    if (!navigator.geolocation) {
      setLocationErrorType('unsupported')
      setShowLocationDenied(true)
      return
    }

    navigator.geolocation.getCurrentPosition(
      (position) => {
        setShowLocationDenied(false)
        loadCafes({
          originLat: position.coords.latitude,
          originLng: position.coords.longitude,
          sort: 'DISTANCE_ASC',
          page: 0,
          size: 20,
        })
      },
      (error) => {
        if (error.code === 1) {
          setLocationErrorType('denied')
        } else if (error.code === 3) {
          setLocationErrorType('timeout')
        } else {
          setLocationErrorType('unavailable')
        }

        setShowLocationDenied(true)
      },
      { enableHighAccuracy: true, timeout: 10000 },
    )
  }

  const handleRegionSearch = (region = searchText) => {
    const keyword = region.trim()
    if (!keyword) return

    setSearchText(keyword)
    setShowLocationDenied(false)
    loadCafes({
      q: keyword,
      sort: 'NAME_ASC',
      page: 0,
      size: 20,
    })
  }

  return (
    <main className="home-page">
      <header className="home-header">
        <a className="home-brand" href="/" aria-label="빈틈 홈">
          <span className="home-brand__mark">빈</span>
          <strong>빈틈</strong>
          <span className="home-brand__divider" />
          <span className="home-brand__tagline">실시간 목적 기반 공간 상태 탐색</span>
        </a>

        <nav className="home-nav" aria-label="주요 메뉴">
          <a className="is-active" href="/">공간 탐색</a>
          <a href="/reports">실시간 제보</a>
          <a href="/partner">매장 등록</a>
          <a href="/guide">공간 가이드</a>
        </nav>

        <div className="home-header__actions">
          <a href="/partner">가맹점 관계</a>
          <a className="home-login-button" href="/login">로그인 / 회원가입</a>
        </div>
      </header>

      <section className="home-hero">
        <span className="home-status">
          <span /> 실시간 공간 상태 모니터링 활성화
        </span>
        <h1>지금 비어있는 카페, 바로 찾아드려요</h1>
        <p>
          혼잡도, 좌석 가능 여부, 콘센트, 소음환경을 실시간으로 확인하고
          <br />
          목적에 딱 맞는 최적의 공간을 빠르게 찾아보세요.
        </p>

        <form
          className="home-search"
          onSubmit={(event) => {
            event.preventDefault()
            handleRegionSearch()
          }}
        >
          <span aria-hidden="true">⌕</span>
          <input
            value={searchText}
            onChange={(event) => setSearchText(event.target.value)}
            placeholder="목적에 맞는 공간을 빠르게 찾아보세요 (예: 강남역 노트북 스터디)"
            aria-label="지역 또는 카페 검색"
          />
          <button type="submit">공간 찾기 <span>→</span></button>
        </form>

        <div className="home-tags">
          <span>추천 태그</span>
          {['지금 1인석 여유로운 곳', '공부하기 좋은 넓직한 카페', '콘센트 있는 조용한 카페'].map((tag) => (
            <button key={tag} type="button" onClick={() => setSearchText(tag)}>
              # {tag}
            </button>
          ))}
        </div>

        <div className="home-guide">
          <p className="home-section-eyebrow">이용 가이드 · 빈틈을 이렇게 이용해요</p>
          <div className="home-guide__grid">
            {guideItems.map((item) => (
              <article className="home-guide-card" key={item.number}>
                <span className="home-guide-card__number">{item.number}</span>
                <strong>{item.title}</strong>
                <p>{item.description}</p>
              </article>
            ))}
          </div>
        </div>
      </section>

      <section className="home-purpose">
        <p>어떤 목적으로 공간을 찾고 있나요?</p>
        <div className="home-purpose__list">
          {purposes.map((purpose) => (
            <button
              type="button"
              key={purpose.label}
              className={selectedPurpose === purpose.label ? 'is-selected' : ''}
              onClick={() => {
                setSelectedPurpose(purpose.label)
                if (purpose.label === '내 주변 공간') handleLocationSearch()
              }}
            >
              <span aria-hidden="true">{purpose.icon}</span>
              {purpose.label}
            </button>
          ))}
        </div>
      </section>

      <section className="home-recommend">
        <div className="home-section-heading">
          <div>
            <h2>혼자 가기 좋은 추천 공간</h2>
            <p>현재 위치와 목적을 기준으로 탐색할 수 있는 공간입니다.</p>
          </div>
          <a href="/cafes">전체보기 <span>›</span></a>
        </div>
        {isLoading ? (
          <div className="home-empty-state" role="status">
            <strong>카페 정보를 불러오는 중입니다.</strong>
            <p>잠시만 기다려 주세요.</p>
          </div>
        ) : searchError ? (
          <div className="home-empty-state" role="alert">
            <strong>카페 정보를 불러오지 못했습니다.</strong>
            <p>{searchError}</p>
          </div>
        ) : cafes.length > 0 ? (
          <div className="home-cafe-list">
            {cafes.map((cafe) => (
              <article className="home-cafe-card" key={cafe.cafeId}>
                <div className="home-cafe-card__main">
                  <strong>{cafe.name}</strong>
                  <p>{cafe.address || '주소 정보 없음'}</p>
                  <div className="home-cafe-card__details">
                    {cafe.distanceMeters != null && (
                      <span>
                        {cafe.distanceMeters >= 1000
                          ? `${(cafe.distanceMeters / 1000).toFixed(1)}km`
                          : `${cafe.distanceMeters}m`}
                      </span>
                    )}
                    {cafe.wifiAvailable === true && <span>와이파이</span>}
                    {cafe.outletAvailable === true && <span>콘센트</span>}
                    {cafe.noiseLevel && <span>소음 {cafe.noiseLevel}</span>}
                  </div>
                </div>
              </article>
            ))}
          </div>
        ) : hasSearched ? (
          <div className="home-empty-state">
            <strong>검색 결과가 없습니다.</strong>
            <p>다른 지역이나 검색어로 다시 찾아보세요.</p>
          </div>
        ) : (
          <div className="home-empty-state">
            <span aria-hidden="true">⌖</span>
            <strong>주변 공간을 확인해 보세요.</strong>
            <p>위치 권한을 허용하거나 지역을 검색하면 카페 정보를 확인할 수 있어요.</p>
            <button type="button" onClick={handleLocationSearch}>내 주변 공간 찾기</button>
          </div>
        )}
      </section>

      <section className="home-map-section">
        <div className="home-section-heading">
          <div>
            <h2>내 주변 카페 지도</h2>
            <p>현재 위치를 기준으로 탐색된 실시간 공간 정보</p>
          </div>
          <div className="home-map-actions">
            <button type="button" onClick={handleLocationSearch}>↻ 새로고침</button>
            <button type="button" onClick={handleLocationSearch}>지도 크게보기 →</button>
          </div>
        </div>
        <div className="home-map-placeholder">
          <div className="home-map-tabs">
            <span className="is-active">전체</span>
            <span>좌석 여유</span>
            <span>24시간 영업</span>
          </div>
          <div className="home-map-center">
            <span>⌖</span>
            <strong>내 위치</strong>
          </div>
          <p>위치 정보와 카페 데이터를 불러오면 지도에 표시됩니다.</p>
        </div>
      </section>

      <section className="home-partner-banner">
        <div>
          <span>가맹점 파트너십</span>
          <h2>매장 혼잡도와 빈 좌석을 효율적으로 관리하고 싶으신가요?</h2>
          <p>빈틈 비즈니스 관리 시스템으로 매장 운영과 고객 경험을 향상해 보세요.</p>
        </div>
        <a href="/partner">가맹점 등록 문의 →</a>
      </section>

      {showLocationDenied && (
        <LocationDeniedModal
          regions={regions}
          errorType={locationErrorType}
          onClose={() => setShowLocationDenied(false)}
          onSearchRegion={handleRegionSearch}
          onRetry={handleLocationSearch}
        />
      )}
    </main>
  )
}

export default HomePage
