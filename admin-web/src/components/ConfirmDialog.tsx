import type { ReactNode } from 'react';
import { X } from 'lucide-react';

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
  primary: 'bg-[#006B46] hover:bg-[#005738] text-white',
  danger: 'bg-[#BA1A1A] hover:bg-[#991515] text-white',
  amber: 'bg-amber-600 hover:bg-amber-700 text-white',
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
  if (!open) return null;

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/45 p-4"
      role="dialog"
      aria-modal="true"
      aria-labelledby="confirm-dialog-title"
    >
      <div className="w-full max-w-lg rounded-2xl border border-slate-200 bg-white shadow-xl">
        <div className="flex items-start justify-between gap-4 border-b border-slate-100 px-6 py-4">
          <h2 id="confirm-dialog-title" className="text-lg font-semibold text-slate-900">
            {title}
          </h2>
          <button
            type="button"
            onClick={onClose}
            aria-label="Đóng hộp thoại"
            className="rounded-lg p-1 text-slate-400 hover:bg-slate-100 hover:text-slate-600"
          >
            <X className="h-5 w-5" />
          </button>
        </div>

        <div className="space-y-3 px-6 py-4 text-sm text-slate-700">
          {description && <p>{description}</p>}
          {children}
        </div>

        <div className="flex items-center justify-end gap-2 border-t border-slate-100 px-6 py-4">
          <button
            type="button"
            onClick={onClose}
            disabled={busy}
            className="rounded-xl border border-slate-200 bg-white px-4 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50 disabled:opacity-50"
          >
            {cancelLabel}
          </button>
          {!hideConfirm && onConfirm && (
            <button
              type="button"
              onClick={onConfirm}
              disabled={busy}
              className={`rounded-xl px-4 py-2 text-sm font-medium transition-colors disabled:opacity-50 ${BUTTON_STYLES[variant]}`}
            >
              {busy ? 'Đang xử lý...' : confirmLabel}
            </button>
          )}
        </div>
      </div>
    </div>
  );
}
