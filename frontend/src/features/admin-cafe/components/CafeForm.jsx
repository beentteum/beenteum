import { useRef, useState } from 'react'
import { Link, useLocation } from 'react-router'
import { getCafeErrorMessage } from '../utils/cafeErrorUtils'
import CafeBasicInfoForm from './CafeBasicInfoForm'
import CafeBusinessHoursForm from './CafeBusinessHoursForm'
import CafeSeatInfoForm from './CafeSeatInfoForm'
import CafeFacilityForm from './CafeFacilityForm'
import CafeImageForm from './CafeImageForm'
import { createEmptyCafeForm, mapCafeFormToRequest } from '../utils/cafeFormUtils'
import { buildCafePatchRequest } from '../utils/cafePatchUtils'
import { validateCafeForm } from '../utils/validation'
import { hasCafeImageChanges } from '../utils/cafeImagePlan'

function hasFormChanges(form, initialForm) {
  if (hasCafeImageChanges(form)) return true
  return JSON.stringify(form) !== JSON.stringify(initialForm)
}

export default function CafeForm({ mode = 'create', initialValues, onSubmit, onCancel }) {
  const location = useLocation()
  const formRef = useRef(null)
  const submittingRef = useRef(false)
  const [initialForm] = useState(() => structuredClone(initialValues ?? createEmptyCafeForm()))
  const [form, setForm] = useState(() => structuredClone(initialForm))
  const [errors, setErrors] = useState({})
  const [isSubmitting, setIsSubmitting] = useState(false)
  const [hasAttemptedSubmit, setHasAttemptedSubmit] = useState(false)
  const [submitError, setSubmitError] = useState('')
  const [needsLogin, setNeedsLogin] = useState(false)
  const [saveOutcomeUnknown, setSaveOutcomeUnknown] = useState(false)
  const isEditMode = mode === 'edit'
  const isDirty = hasFormChanges(form, initialForm)
  const errorCount = Object.keys(errors).length

  function handleChange(nextForm) {
    if (submittingRef.current) return
    setForm(nextForm)
    if (!saveOutcomeUnknown && !needsLogin) setSubmitError('')
    if (hasAttemptedSubmit) setErrors(validateCafeForm(nextForm))
  }

  function focusFirstError() {
    requestAnimationFrame(() => {
      const formElement = formRef.current
      if (!formElement) return
      const firstInvalidField = formElement.querySelector(
        'input[aria-invalid="true"]:not(:disabled), select[aria-invalid="true"]:not(:disabled), textarea[aria-invalid="true"]:not(:disabled)',
      )
      const firstErrorMessage = formElement.querySelector('.admin-cafe-form__field-error')
      const firstErrorGroup = formElement.querySelector('[aria-invalid="true"]')
      const target = firstInvalidField || firstErrorMessage || firstErrorGroup
      if (!target) return
      target.scrollIntoView({ block: 'center', behavior: 'auto' })
      if (firstInvalidField) firstInvalidField.focus({ preventScroll: true })
    })
  }

  async function handleSubmit(event) {
    event.preventDefault()
    if (submittingRef.current || saveOutcomeUnknown || needsLogin || (isEditMode && !isDirty)) return
    setHasAttemptedSubmit(true)
    setSubmitError('')
    const validationErrors = validateCafeForm(form)
    setErrors(validationErrors)
    if (Object.keys(validationErrors).length > 0) {
      focusFirstError()
      return
    }
    submittingRef.current = true
    setIsSubmitting(true)
    try {
      const request = mapCafeFormToRequest(form)
      const patch = isEditMode ? buildCafePatchRequest(initialForm, form) : null
      await onSubmit({
        request,
        patch,
        images: {
          existingImages: structuredClone(initialForm.existingImages ?? []),
          mainImageFile: form.mainImageFile,
          additionalImageFiles: [...(form.additionalImageFiles ?? [])],
          removedImageIds: [...(form.removedImageIds ?? [])],
          replacementImageFiles: { ...(form.replacementImageFiles ?? {}) },
        },
      })
    } catch (error) {
      setSubmitError(getCafeErrorMessage(error, '카페 정보를 저장하지 못했습니다.'))
      setNeedsLogin(error?.response?.status === 401)
      setSaveOutcomeUnknown(Boolean(error?.saveOutcomeUnknown))
    } finally {
      submittingRef.current = false
      setIsSubmitting(false)
    }
  }

  function handleCancel() {
    if (submittingRef.current) return
    if (isDirty && !window.confirm('작성하거나 수정한 내용이 저장되지 않습니다. 취소하시겠습니까?')) return
    onCancel()
  }

  return (
    <form ref={formRef} className="admin-cafe-form" onSubmit={handleSubmit}
      aria-label={isEditMode ? '카페 정보 수정' : '신규 카페 등록'} aria-busy={isSubmitting} noValidate>
      <div className="admin-cafe-form__intro">
        <p className="admin-cafe-form__help">
          <span className="admin-cafe-form__required">*</span>{' '}표시된 항목은 필수 입력 항목입니다.
        </p>
        {isEditMode && (
          <>
            <p className="admin-cafe-form__help">변경한 정보는 저장 버튼을 눌러야 반영됩니다.</p>
            <p className="admin-cafe-form__help">기존 필수 정보가 누락된 경우 해당 정보를 보완해야 수정할 수 있습니다.</p>
          </>
        )}
      </div>
      {errorCount > 0 && (
        <div className="admin-cafe-form__validation-summary" role="alert">
          <strong>입력 정보를 확인해 주세요.</strong>
          <p>수정이 필요한 입력 항목이{' '}{errorCount}개 있습니다.</p>
        </div>
      )}
      <CafeBasicInfoForm form={form} errors={errors} onChange={handleChange} isSubmitting={isSubmitting} />
      <CafeBusinessHoursForm form={form} errors={errors} onChange={handleChange} isSubmitting={isSubmitting} />
      <CafeSeatInfoForm form={form} errors={errors} onChange={handleChange} isSubmitting={isSubmitting} />
      <CafeFacilityForm form={form} errors={errors} onChange={handleChange} isSubmitting={isSubmitting} />
      <CafeImageForm form={form} errors={errors} onChange={handleChange} isSubmitting={isSubmitting} />
      {submitError && (
        <div className="admin-cafe-form__submit-error" role="alert">
          <p>{submitError}</p>
          {needsLogin && <Link to="/admin/login" state={{ adminCafeReturnTo: location.pathname }} onClick={(event) => {
            if (isDirty && !window.confirm('다시 로그인하면 작성 중인 내용이 사라집니다. 이동하시겠습니까?')) event.preventDefault()
          }}>관리자 다시 로그인</Link>}
          {saveOutcomeUnknown && <Link to="/admin/spaces">카페 목록에서 저장 결과 확인</Link>}
        </div>
      )}
      <footer className="admin-cafe-form__actions">
        <div className="admin-cafe-form__actions-info">
          {isSubmitting ? (
            <span role="status">카페 정보를 저장하는 중입니다.</span>
          ) : isDirty ? (
            <span>저장되지 않은 변경사항이 있습니다.</span>
          ) : (
            <span>{isEditMode ? '변경사항이 없습니다.' : '카페 정보를 입력해 주세요.'}</span>
          )}
        </div>
        <div className="admin-cafe-form__actions-buttons">
          <button type="button" className="admin-cafe-button admin-cafe-button--secondary" onClick={handleCancel} disabled={isSubmitting}>취소</button>
          <button type="submit" className="admin-cafe-button admin-cafe-button--primary" disabled={isSubmitting || saveOutcomeUnknown || needsLogin || (isEditMode && !isDirty)}>
            {isSubmitting ? '저장 중...' : isEditMode ? '수정 저장' : '카페 등록'}
          </button>
        </div>
      </footer>
    </form>
  )
}
