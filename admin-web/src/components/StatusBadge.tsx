import type { RouteStatus } from '../api/types';
import { routeStatusLabel } from '../utils/formatters';

interface StatusBadgeProps {
  status: RouteStatus;
}

const STATUS_STYLES: Record<RouteStatus, string> = {
  PUBLISHED: 'bg-brand-soft/55 text-brand-ink border-brand/25',
  DRAFT: 'bg-amber-50 text-amber-800 border-amber-200',
  ARCHIVED: 'bg-surface-high text-ink-muted border-outline',
};

export function StatusBadge({ status }: StatusBadgeProps) {
  return (
    <span
      className={`inline-flex items-center rounded-full border px-2.5 py-0.5 text-xs font-semibold ${STATUS_STYLES[status]}`}
    >
      {routeStatusLabel(status)}
    </span>
  );
}
