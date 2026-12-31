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
  primary: 'bg-[#0CA656] hover:bg-[#0A8F49] text-white',
  danger: 'bg-[#BA1A1A] hover:bg-[#991515] text-white',
  amber: 'bg-[#F59E0B] hover:bg-[#D97706] text-white',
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
      className="fixed inset-0 z-50 flex items-center justify-center bg-[#161D17]/45 p-4"
      role="dialog"
      aria-modal="true"
      aria-labelledby="confirm-dialog-title"
    >
      <div className="w-full max-w-md rounded-3xl border border-[#BCCABC]/80 bg-white shadow-xl">
        <div className="flex items-start justify-between gap-4 border-b border-[#E3EAE0] px-6 py-4">
          <h2 id="confirm-dialog-title" className="text-base font-semibold text-[#161D17]">
            {title}
          </h2>
          <button
            type="button"
            onClick={onClose}
            aria-label="Đóng hộp thoại"
            className="rounded-full p-1 text-[#6D7B6E] hover:bg-[#EEF6EB] hover:text-[#161D17]"
          >
            <X className="h-5 w-5" />
          </button>
        </div>

        <div className="space-y-3 px-6 py-4 text-sm text-[#3D4A3F]">
          {description && <p>{description}</p>}
          {children}
        </div>

        <div className="flex items-center justify-end gap-2 border-t border-[#E3EAE0] px-6 py-4">
          <button
            type="button"
            onClick={onClose}
            disabled={busy}
            className="rounded-full border border-[#BCCABC] bg-white px-4 py-2 text-sm font-medium text-[#3D4A3F] hover:bg-[#EEF6EB] disabled:opacity-50"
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
      </div>
    </div>
  );
}
