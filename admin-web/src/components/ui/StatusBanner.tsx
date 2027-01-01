import { AlertCircle, AlertTriangle } from 'lucide-react';

interface StatusBannerProps {
  variant: 'error' | 'success' | 'warning';
  message: string;
  onDismiss?: () => void;
  compact?: boolean;
  className?: string;
}

const VARIANT_CLASSES = {
  error: 'border-red-200 bg-red-50 text-danger',
  success: 'border-brand/25 bg-brand-soft/45 text-brand-ink',
  warning: 'border-amber-300 bg-amber-50 text-amber-900',
} as const;

export function StatusBanner({
  variant,
  message,
  onDismiss,
  compact = false,
  className = '',
}: StatusBannerProps) {
  const role = variant === 'error' ? 'alert' : 'status';
  const sizeClass = compact ? 'px-4 py-2 text-xs font-medium' : 'px-4 py-2.5 text-sm';

  return (
    <div
      role={role}
      className={`flex items-center justify-between gap-3 rounded-2xl border ${VARIANT_CLASSES[variant]} ${sizeClass} ${className}`.trim()}
    >
      <div className="flex items-start gap-2">
        {variant === 'error' && <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" />}
        {variant === 'warning' && (
          <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0 text-amber-600" />
        )}
        <span>{message}</span>
      </div>
      {onDismiss && (
        <button
          type="button"
          onClick={onDismiss}
          className="shrink-0 text-xs font-semibold underline hover:no-underline"
        >
          Ẩn
        </button>
      )}
    </div>
  );
}
