import { useEffect, useRef, useState } from 'react'

import {
  IMAGE_LIMITS,
} from '../utils/cafeFormConstants'

import {
  validateImageFile,
} from '../utils/validation'

const ACCEPTED_TYPES =
  IMAGE_LIMITS.ACCEPTED_TYPES.join(',')


/**
 * 이미지 미리보기 URL 관리
 *
 * DOM 이미지 요소에 Object URL을 연결하고,
 * 파일 변경 또는 컴포넌트 제거 시 URL을 해제한다.
 */
function ImagePreview({
  file,
  imageUrl,
  alt,
}) {
  const imageRef = useRef(null)

  useEffect(() => {
    const image = imageRef.current

    if (!file || !image) {
      return
    }

    const url = URL.createObjectURL(file)

    image.src = url

    return () => {
      image.removeAttribute('src')
      URL.revokeObjectURL(url)
    }
  }, [file])

  if (file) {
    return (
      <img
        key="local-preview"
        ref={imageRef}
        className="admin-cafe-image__preview"
        alt={alt}
      />
    )
  }

  if (!imageUrl) {
    return (
      <div className="admin-cafe-image__placeholder">
        이미지 없음
      </div>
    )
  }

  return (
    <img
      key="existing-preview"
      className="admin-cafe-image__preview"
      src={imageUrl}
      alt={alt}
    />
  )
}


/**
 * 이미지 카드
 */
function ImageCard({
  file,
  image,
  label,
  onRemove,
  removeLabel,
  isSubmitting,
}) {
  const fileName =
    file?.name ||
    image?.originalFilename ||
    label

  return (
    <div className="admin-cafe-image__card">
      <div className="admin-cafe-image__thumbnail">
        <ImagePreview
          file={file}
          imageUrl={image?.imageUrl}
          alt={label}
        />

        <button
          type="button"
          className="admin-cafe-image__remove"
          aria-label={removeLabel ?? `${label} 삭제`}
          onClick={onRemove}
          disabled={isSubmitting}
        >
          ×
        </button>
      </div>

      <p
        className="admin-cafe-image__filename"
        title={fileName}
      >
        {fileName}
      </p>
    </div>
  )
}

/**
 * 이미지 등록 버튼
 */
function ImageUpload({
  id,
  label,
  multiple = false,
  disabled = false,
  onSelect,
}) {
  function handleChange(event) {
    const files = Array.from(
      event.target.files ?? [],
    )

    if (files.length > 0) {
      onSelect(files)
    }

    // 동일한 파일을 다시 선택할 수 있도록 초기화
    event.target.value = ''
  }

  return (
    <div className="admin-cafe-image__upload">
      <input
        id={id}
        type="file"
        className="admin-cafe-image__file-input"
        accept={ACCEPTED_TYPES}
        multiple={multiple}
        disabled={disabled}
        onChange={handleChange}
        aria-label={label}
      />

      <label
        htmlFor={id}
        className={
          'admin-cafe-image__upload-label' +
          (disabled
            ? ' admin-cafe-image__upload-label--disabled'
            : '')
        }
      >
        <span
          className="admin-cafe-image__upload-icon"
          aria-hidden="true"
        >
          +
        </span>

        <strong>{label}</strong>

        <span className="admin-cafe-form__help">
          최대 5MB
        </span>
      </label>
    </div>
  )
}

/** 키보드로도 실행할 수 있는 개별 이미지 변경 버튼. */
function ImageReplaceButton({ label, disabled, onSelect }) {
  const inputRef = useRef(null)
  return (
    <>
      <button type="button"
        className="admin-cafe-button admin-cafe-button--secondary"
        aria-label={label}
        disabled={disabled}
        onClick={() => inputRef.current?.click()}>
        이미지 변경
      </button>
      <input ref={inputRef} type="file" hidden
        accept={ACCEPTED_TYPES} disabled={disabled}
        onChange={(event) => {
          onSelect(Array.from(event.target.files ?? []))
          event.target.value = ''
        }}
      />
    </>
  )
}

/**
 * 필드별 오류 표시
 */
function FieldError({ message }) {
  if (!message) {
    return null
  }

  return (
    <p
      className="admin-cafe-form__field-error"
      role="alert"
    >
      {message}
    </p>
  )
}

/**
 * 관리자 카페 등록·수정 이미지 입력 영역
 *
 * 기존 이미지와 신규 파일을 분리하여 관리한다.
 * 실제 이미지 업로드는 저장 API에서 처리한다.
 */
export default function CafeImageForm({
  form,
  errors = {},
  onChange,
  isSubmitting = false,
}) {
  const [mainError, setMainError] =
    useState('')

  const [
    additionalError,
    setAdditionalError,
  ] = useState('')

  const removedImageIds =
    form.removedImageIds ?? []

  const removedIdSet = new Set(
    removedImageIds.map(String),
  )

  const existingImages = (
    form.existingImages ?? []
  ).filter(
    (image) =>
      !removedIdSet.has(
        String(image.imageId),
      ),
  )

  const existingMainImage =
    existingImages.find(
      (image) => image.imageType === 'MAIN',
    ) ?? null

  const existingAdditionalImages =
    existingImages.filter(
      (image) =>
        image.imageType === 'ADDITIONAL',
    )

  const replacements = form.replacementImageFiles ?? {}

  const additionalFiles =
    form.additionalImageFiles ?? []

  const hasMainImage = Boolean(
    form.mainImageFile ||
    existingMainImage,
  )

  const additionalCount =
    existingAdditionalImages.length +
    additionalFiles.length

  const remainingAdditionalCount =
    Math.max(
      0,
      IMAGE_LIMITS.MAX_ADDITIONAL_IMAGES -
        additionalCount,
    )

  /**
   * 대표 이미지 선택 및 교체
   */
  function handleMainImageSelect(files) {
    if (isSubmitting) {
      return
    }

    const file = files[0]

    if (!file) {
      return
    }

    const error = validateImageFile(file)

    if (error) {
      setMainError(error)
      return
    }

    setMainError('')

    onChange({
      ...form,
      mainImageFile: file,
    })
  }

  /**
   * 대표 이미지 삭제
   *
   * 신규 파일만 제거하면 기존 대표 이미지는
   * 다시 표시된다.
   */
  function handleMainImageRemove() {
    if (isSubmitting) {
      return
    }

    setMainError('')

    if (form.mainImageFile) {
      onChange({
        ...form,
        mainImageFile: null,
      })

      return
    }

    if (existingMainImage) {
      handleExistingImageRemove(
        existingMainImage.imageId,
      )
    }
  }

  /**
   * 추가 이미지 선택
   */
  function handleAdditionalImageSelect(files) {
    if (isSubmitting) {
      return
    }

    if (
      files.length >
      remainingAdditionalCount
    ) {
      setAdditionalError(
        `추가 이미지는 ${remainingAdditionalCount}개 더 등록할 수 있습니다.`,
      )

      return
    }

    for (const file of files) {
      const error =
        validateImageFile(file)

      if (error) {
        setAdditionalError(
          `${file.name}: ${error}`,
        )

        return
      }
    }

    setAdditionalError('')

    onChange({
      ...form,
      additionalImageFiles: [
        ...additionalFiles,
        ...files,
      ],
    })
  }

  /**
   * 새로 선택한 추가 이미지 삭제
   */
  function handleAdditionalFileRemove(index) {
    if (isSubmitting) {
      return
    }

    setAdditionalError('')

    onChange({
      ...form,
      additionalImageFiles:
        additionalFiles.filter(
          (_, fileIndex) =>
            fileIndex !== index,
        ),
    })
  }

  function handleAdditionalReplace(imageId, files) {
    if (isSubmitting || !files[0]) return
    const error = validateImageFile(files[0])
    if (error) {
      setAdditionalError(error)
      return
    }
    setAdditionalError('')
    onChange({
      ...form,
      replacementImageFiles: {
        ...replacements,
        [String(imageId)]: files[0],
      },
    })
  }

  function handleReplacementCancel(imageId) {
    if (isSubmitting) return
    const next = { ...replacements }
    delete next[String(imageId)]
    setAdditionalError('')
    onChange({ ...form, replacementImageFiles: next })
  }

  /**
   * 기존 이미지 삭제 대상 등록
   *
   * 저장 완료 전에는 실제 서버에서
   * 이미지가 삭제되지 않는다.
   */
  function handleExistingImageRemove(imageId) {
    if (isSubmitting) {
      return
    }

    setMainError('')
    setAdditionalError('')

    const nextReplacements = { ...replacements }
    delete nextReplacements[String(imageId)]

    onChange({
      ...form,
      replacementImageFiles: nextReplacements,
      removedImageIds: [
        ...new Set([
          ...removedImageIds.map(String),
          String(imageId),
        ]),
      ],
    })
  }

  /**
   * 기존 이미지 삭제 취소
   */
  function handleRestoreImage(imageId) {
    if (isSubmitting) {
      return
    }

    const image = (
      form.existingImages ?? []
    ).find(
      (item) =>
        String(item.imageId) ===
        String(imageId),
    )

    if (!image) {
      return
    }

    if (
      image.imageType === 'MAIN' &&
      hasMainImage
    ) {
      setMainError(
        '현재 대표 이미지를 제거한 후 복원해 주세요.',
      )

      return
    }

    if (
      image.imageType === 'ADDITIONAL' &&
      remainingAdditionalCount === 0
    ) {
      setAdditionalError(
        '추가 이미지 등록 공간을 확보한 후 복원해 주세요.',
      )

      return
    }

    setMainError('')
    setAdditionalError('')

    onChange({
      ...form,
      removedImageIds:
        removedImageIds.filter(
          (id) =>
            String(id) !==
            String(imageId),
        ),
    })
  }

  const removedImages = (
    form.existingImages ?? []
  ).filter(
    (image) =>
      removedIdSet.has(
        String(image.imageId),
      ),
  )

  return (
    <section
      className="admin-cafe-form__section"
      aria-labelledby="admin-cafe-image-title"
    >
      {/* 영역 제목 */}
      <header className="admin-cafe-form__section-header">
        <h2 id="admin-cafe-image-title">
          카페 이미지
        </h2>

        <p>
          카페의 대표 이미지와
          추가 이미지를 등록해 주세요.
        </p>
      </header>

      <fieldset
        className="admin-cafe-form__fieldset"
        disabled={isSubmitting}
      >
        {/* 대표 이미지 */}
        <div className="admin-cafe-image__group">
          <div className="admin-cafe-image__group-header">
            <h3>대표 이미지</h3>

            <span>
              {hasMainImage ? 1 : 0}
              {' / '}
              {IMAGE_LIMITS.MAX_MAIN_IMAGES}
            </span>
          </div>

          <div className="admin-cafe-image__main">
            {hasMainImage ? (
              <ImageCard
                file={form.mainImageFile}
                image={existingMainImage}
                label="대표 이미지"
                removeLabel={form.mainImageFile && existingMainImage ? "대표 이미지 교체 취소" : undefined}
                onRemove={handleMainImageRemove}
                isSubmitting={isSubmitting}
              />
            ) : (
              <ImageUpload
                id="admin-cafe-main-image"
                label="대표 이미지 등록"
                disabled={isSubmitting}
                onSelect={handleMainImageSelect}
              />
            )}

            {hasMainImage && (
              <ImageUpload
                id="admin-cafe-main-image-replace"
                label="대표 이미지 변경"
                disabled={isSubmitting}
                onSelect={handleMainImageSelect}
              />
            )}
          </div>

          {form.mainImageFile &&
            existingMainImage && (
              <p className="admin-cafe-form__help">
                저장 시 기존 대표 이미지가
                새 이미지로 교체됩니다. X 버튼으로 교체를 취소할 수 있습니다.
              </p>
            )}

          <FieldError
            message={
              mainError ||
              errors.mainImageFile
            }
          />
        </div>

        {/* 추가 이미지 */}
        <div className="admin-cafe-image__group">
          <div className="admin-cafe-image__group-header">
            <h3>추가 이미지</h3>

            <span>
              {additionalCount}
              {' / '}
              {IMAGE_LIMITS.MAX_ADDITIONAL_IMAGES}
            </span>
          </div>

          <div className="admin-cafe-image__grid">
            {/* 기존 추가 이미지 */}
            {existingAdditionalImages.map(
              (image, index) => (
                <div key={image.imageId}>
                  <ImageCard
                    file={replacements[String(image.imageId)]}
                    image={image}
                    label={`기존 추가 이미지 ${index + 1}`}
                    removeLabel={replacements[String(image.imageId)] ? `추가 이미지 ${index + 1} 교체 취소` : undefined}
                    onRemove={() => {
                      if (replacements[String(image.imageId)]) {
                        handleReplacementCancel(image.imageId)
                      } else {
                        handleExistingImageRemove(image.imageId)
                      }
                    }}
                    isSubmitting={isSubmitting}
                  />
                  <ImageReplaceButton
                    label={`추가 이미지 ${index + 1} 변경`}
                    disabled={isSubmitting}
                    onSelect={(files) => handleAdditionalReplace(image.imageId, files)}
                  />
                  {replacements[String(image.imageId)] && (
                    <button type="button"
                      className="admin-cafe-button admin-cafe-button--secondary"
                      onClick={() => handleReplacementCancel(image.imageId)}
                      disabled={isSubmitting}>
                      교체 취소
                    </button>
                  )}
                  <FieldError message={errors[`replacementImageFiles.${image.imageId}`]} />
                </div>
              ),
            )}

            {/* 신규 추가 이미지 */}
            {additionalFiles.map(
              (file, index) => (
                <div
                  key={`${file.name}-${file.lastModified}-${index}`}
                >
                  <ImageCard
                    file={file}
                    label={`신규 추가 이미지 ${index + 1}`}
                    onRemove={() =>
                      handleAdditionalFileRemove(
                        index,
                      )
                    }
                    isSubmitting={isSubmitting}
                  />

                  <FieldError
                    message={
                      errors[
                        `additionalImageFiles.${index}`
                      ]
                    }
                  />
                </div>
              ),
            )}

            {/* 추가 이미지 등록 */}
            {remainingAdditionalCount > 0 && (
              <ImageUpload
                id="admin-cafe-additional-images"
                label="추가 이미지 등록"
                multiple
                disabled={isSubmitting}
                onSelect={
                  handleAdditionalImageSelect
                }
              />
            )}
          </div>

          <p className="admin-cafe-form__help">
            추가 이미지 {remainingAdditionalCount}개를
            더 등록할 수 있습니다.
          </p>

          <FieldError
            message={
              additionalError ||
              errors.additionalImageFiles
            }
          />
        </div>

        {/* 삭제 예정인 기존 이미지 */}
        {removedImages.length > 0 && (
          <div className="admin-cafe-image__removed">
            <h3>삭제 예정 이미지</h3>

            <p className="admin-cafe-form__help">
              저장하기 전에는 삭제를 취소할 수 있습니다.
            </p>

            {removedImages.map((image) => (
              <div
                key={image.imageId}
                className="admin-cafe-image__removed-item"
              >
                <span>
                  {image.originalFilename ||
                    (image.imageType === 'MAIN'
                      ? '대표 이미지'
                      : '추가 이미지')}
                </span>

                <button
                  type="button"
                  className="admin-cafe-button admin-cafe-button--secondary"
                  onClick={() =>
                    handleRestoreImage(
                      image.imageId,
                    )
                  }
                  disabled={isSubmitting}
                >
                  삭제 취소
                </button>
              </div>
            ))}
          </div>
        )}

        <FieldError message={errors.images} />

        {/* 이미지 등록 안내 */}
        <div className="admin-cafe-image__notice">
          <h3>이미지 등록 안내</h3>

          <p className="admin-cafe-form__help">
            대표 이미지 최대 1개,
            추가 이미지 최대 4개
          </p>

          <p className="admin-cafe-form__help">
            파일당 최대 5MB
          </p>

          <p className="admin-cafe-form__help">
            JPEG, PNG, WEBP 형식만 등록할 수 있습니다.
          </p>

          <p className="admin-cafe-form__help">
            이미지 등록·교체·삭제는 저장 버튼을 눌러야 반영됩니다.
            삭제와 신규 등록을 함께 요청한 경우 일부 작업만 저장될 수 있습니다.
          </p>
        </div>
      </fieldset>
    </section>
  )
}
