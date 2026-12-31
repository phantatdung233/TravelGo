import type { ReactNode } from 'react';
import { ModalShell } from './ui/ModalShell';

interface ConfirmDialogProps {
  open: boolean;
  title: string;
  description?: string;
  children?: ReactNode;
  confirmLabel?: string;
  cancelLabel?: string;
  variant?: 'primary' | 'danger' | 'amber';
  busy?: boolean;
  hideConfirm?: boolean;
  onConfirm?: () => void;
  onClose: () => void;
}

const BUTTON_STYLES = {
  primary: 'bg-brand hover:bg-brand-hover text-white',
  danger: 'bg-danger hover:bg-danger-hover text-white',
  amber: 'bg-return hover:bg-return-hover text-white',
};

export function ConfirmDialog({
  open,
  title,
  description,
  children,
  confirmLabel = 'Xác nhận',
  cancelLabel = 'Đóng',
  variant = 'primary',
  busy = false,
  hideConfirm = false,
  onConfirm,
  onClose,
}: ConfirmDialogProps) {
  return (
    <ModalShell
      open={open}
      title={title}
      titleId="confirm-dialog-title"
      closeLabel="Đóng hộp thoại"
      onClose={onClose}
    >
      <div className="space-y-3 px-6 py-4 text-sm text-ink-muted">
        {description && <p>{description}</p>}
        {children}
      </div>

      <div className="flex items-center justify-end gap-2 border-t border-surface-high px-6 py-4">
        <button
          type="button"
          onClick={onClose}
          disabled={busy}
          className="rounded-full border border-outline bg-white px-4 py-2 text-sm font-medium text-ink-muted hover:bg-surface-low disabled:opacity-50"
        >
          {cancelLabel}
        </button>
        {!hideConfirm && onConfirm && (
          <button
            type="button"
            onClick={onConfirm}
            disabled={busy}
            className={`rounded-full px-4 py-2 text-sm font-semibold transition-colors disabled:opacity-50 ${BUTTON_STYLES[variant]}`}
          >
            {busy ? 'Đang xử lý...' : confirmLabel}
          </button>
        )}
      </div>
    </ModalShell>
  );
}
