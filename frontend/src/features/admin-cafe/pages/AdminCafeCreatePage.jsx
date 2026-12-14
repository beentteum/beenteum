
import {
  useNavigate,
} from 'react-router'

import CafeForm from '../components/CafeForm'

import {
  createAdminCafe,
  isAdminCafeMockMode,
} from '../services/adminCafeApi'

import {
  getCafeSaveNotice,
} from '../services/adminCafeImageApi'

import '../styles/adminCafe.css'

/**
 * 관리자 신규 카페 등록 페이지
 */
export default function AdminCafeCreatePage() {
  const navigate = useNavigate()

  /**
   * 신규 카페 정보 및 이미지 등록
   */
  async function handleCreate(payload) {
    const result =
      await createAdminCafe(payload)

    const notice =
      getCafeSaveNotice(
        result,
        '카페 등록이 완료되었습니다.',
      )

    /**
     * 카페 기본 정보 등록 이후 이미지 등록에
     * 실패하더라도 신규 카페를 중복 생성하지 않는다.
     */
    navigate('/admin/spaces', {
      replace: true,

      state: {
        notice,
      },
    })
  }

  /**
   * 등록 취소
   */
  function handleCancel() {
    navigate('/admin/spaces')
  }

  return (
    <div className="admin-cafe-page admin-cafe-page--create">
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
          카페 등록
        </span>
      </nav>

      {/* 페이지 헤더 */}
      <header className="admin-cafe-page__header">
        <div>
          <h1>
            카페 등록
          </h1>

          <p>
            신규 카페의 기본 정보 및
            공간 정보를 등록합니다.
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
          등록한 카페 정보는 실제
          데이터베이스에 저장되지 않습니다.
        </div>
      )}

      <CafeForm
        mode="create"
        onSubmit={handleCreate}
        onCancel={handleCancel}
      />
    </div>
  )
}
