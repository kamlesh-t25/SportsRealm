import { useEffect } from 'react';

export default function Modal({
  open,
  title,
  onClose,
  dismissible = true,
  elevated = false,
  headerActions,
  children,
  panelClassName = '',
}) {
  useEffect(() => {
    if (!open) return undefined;
    const onKey = (e) => {
      if (dismissible && e.key === 'Escape') onClose();
    };
    document.addEventListener('keydown', onKey);
    document.body.style.overflow = 'hidden';
    return () => {
      document.removeEventListener('keydown', onKey);
      document.body.style.overflow = '';
    };
  }, [open, onClose, dismissible]);

  if (!open) return null;

  function handleBackdropClick(e) {
    if (dismissible) {
      onClose();
      return;
    }
    e.preventDefault();
    e.stopPropagation();
  }

  return (
    <div
      className={`modal-backdrop${dismissible ? '' : ' modal-backdrop--locked'}${elevated ? ' modal-backdrop--elevated' : ''}`}
      onClick={handleBackdropClick}
      role="presentation"
    >
      <div
        className={`modal-panel${panelClassName ? ` ${panelClassName}` : ''}`}
        onClick={(e) => e.stopPropagation()}
        role="dialog"
        aria-modal="true"
        aria-label={title}
      >
        <div className="modal-header">
          <h3 style={{ margin: 0 }}>{title}</h3>
          <div className="modal-header-actions">
            {headerActions}
            {dismissible ? (
              <button type="button" className="modal-close" onClick={onClose} aria-label="Close">
                ×
              </button>
            ) : null}
          </div>
        </div>
        <div className="modal-body">{children}</div>
      </div>
    </div>
  );
}
