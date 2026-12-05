import { useEffect, useId } from 'react'

/**
 * QR 인증 관련 공통 Modal.
 * tone: 'success' | 'warning' | 'error' | 'loading'
 * actions: [{ label, onClick, primary }]
 */
export default function FieldAuthModal({ open, tone = 'error', title, children, actions = [], onClose }) {
  const titleId = useId()

  useEffect(() => {
    if (!open || !onClose) return undefined
    const handleKey = (event) => {
      if (event.key === 'Escape') onClose()
    }
    window.addEventListener('keydown', handleKey)
    return () => window.removeEventListener('keydown', handleKey)
  }, [open, onClose])

  if (!open) return null

  return (
    <div className="qr-modal__backdrop" onClick={tone === 'loading' ? undefined : onClose}>
      <div
        className={`qr-modal qr-modal--${tone}`}
        role={tone === 'loading' ? 'alertdialog' : 'dialog'}
        aria-modal="true"
        aria-labelledby={titleId}
        onClick={(event) => event.stopPropagation()}
      >
        <div className="qr-modal__icon" aria-hidden="true">
          {tone === 'loading' ? <span className="qr-spinner" /> : TONE_ICON[tone]}
        </div>
        <h2 id={titleId} className="qr-modal__title">{title}</h2>
        <div className="qr-modal__body">{children}</div>
        {actions.length > 0 && (
          <div className="qr-modal__actions">
            {actions.map((action) => (
              <button
                key={action.label}
                type="button"
                className={`qr-button${action.primary ? ' qr-button--primary' : ''}`}
                onClick={action.onClick}
              >
                {action.label}
              </button>
            ))}
          </div>
        )}
      </div>
    </div>
  )
}

const TONE_ICON = {
  success: '✓',
  warning: '!',
  error: '✕',
}
