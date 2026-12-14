import { useCallback, useEffect, useState } from 'react';

export function useConfirmDialog() {
  const [dialog, setDialog] = useState(null);

  const confirm = useCallback((options, action) => {
    return new Promise((resolve) => {
      setDialog({
        title: options.title,
        message: options.message,
        confirmLabel: options.confirmLabel || 'Confirm',
        cancelLabel: options.cancelLabel || 'Cancel',
        danger: options.danger !== false,
        loading: false,
        resolve,
        action,
      });
    });
  }, []);

  async function handleConfirm() {
    if (!dialog) return;
    setDialog((d) => ({ ...d, loading: true }));
    try {
      if (dialog.action) {
        await dialog.action();
      }
      dialog.resolve(true);
      setDialog(null);
    } catch {
      setDialog((d) => (d ? { ...d, loading: false } : d));
      dialog.resolve(false);
      setDialog(null);
    }
  }

  function handleCancel() {
    if (!dialog || dialog.loading) return;
    dialog.resolve(false);
    setDialog(null);
  }

  const ConfirmDialogPortal = dialog ? (
    <ConfirmDialog
      open
      title={dialog.title}
      message={dialog.message}
      confirmLabel={dialog.confirmLabel}
      cancelLabel={dialog.cancelLabel}
      danger={dialog.danger}
      loading={dialog.loading}
      onConfirm={handleConfirm}
      onCancel={handleCancel}
    />
  ) : null;

  return { confirm, ConfirmDialogPortal };
}

export default function ConfirmDialog({
  open,
  title,
  message,
  confirmLabel = 'Confirm',
  cancelLabel = 'Cancel',
  onConfirm,
  onCancel,
  loading = false,
  danger = true,
}) {
  useEffect(() => {
    if (!open) return undefined;
    const onKey = (e) => {
      if (e.key === 'Escape' && !loading) onCancel?.();
    };
    document.addEventListener('keydown', onKey);
    document.body.style.overflow = 'hidden';
    return () => {
      document.removeEventListener('keydown', onKey);
      document.body.style.overflow = '';
    };
  }, [open, loading, onCancel]);

  if (!open) return null;

  return (
    <div
      className="modal-backdrop confirm-dialog-backdrop"
      onClick={loading ? undefined : onCancel}
      role="presentation"
    >
      <div
        className="confirm-dialog"
        onClick={(e) => e.stopPropagation()}
        role="alertdialog"
        aria-modal="true"
        aria-labelledby="confirm-dialog-title"
        aria-describedby="confirm-dialog-message"
      >
        <h3 id="confirm-dialog-title" className="confirm-dialog-title">
          {title}
        </h3>
        <p id="confirm-dialog-message" className="confirm-dialog-message">
          {message}
        </p>
        <div className="confirm-dialog-actions">
          <button
            type="button"
            className="btn btn-secondary"
            onClick={onCancel}
            disabled={loading}
          >
            {cancelLabel}
          </button>
          <button
            type="button"
            className={`btn ${danger ? 'btn-danger' : 'btn-primary'}`}
            onClick={onConfirm}
            disabled={loading}
          >
            {loading ? 'Please wait…' : confirmLabel}
          </button>
        </div>
      </div>
    </div>
  );
}
