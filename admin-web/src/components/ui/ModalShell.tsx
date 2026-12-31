import type { ReactNode } from 'react';
import { X } from 'lucide-react';

interface ModalShellProps {
  open: boolean;
  title: string;
  titleId: string;
  closeLabel: string;
  maxWidthClass?: string;
  panelClassName?: string;
  onClose: () => void;
  children: ReactNode;
}

export function ModalShell({
  open,
  title,
  titleId,
  closeLabel,
  maxWidthClass = 'max-w-md',
  panelClassName = '',
  onClose,
  children,
}: ModalShellProps) {
  if (!open) return null;

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center bg-ink/45 p-4"
      role="dialog"
      aria-modal="true"
      aria-labelledby={titleId}
    >
      <div
        className={`w-full ${maxWidthClass} rounded-3xl border border-outline/80 bg-white shadow-xl ${panelClassName}`.trim()}
      >
        <div className="flex items-start justify-between gap-4 border-b border-surface-high px-6 py-4">
          <h2 id={titleId} className="text-base font-semibold text-ink">
            {title}
          </h2>
          <button
            type="button"
            onClick={onClose}
            aria-label={closeLabel}
            className="rounded-full p-1 text-ink-subtle hover:bg-surface-low hover:text-ink"
          >
            <X className="h-5 w-5" />
          </button>
        </div>
        {children}
      </div>
    </div>
  );
}
