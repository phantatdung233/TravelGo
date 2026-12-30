import type { RouteStatus } from '../api/types';
import { routeStatusLabel } from '../utils/formatters';

interface StatusBadgeProps {
  status: RouteStatus;
}

const STATUS_STYLES: Record<RouteStatus, string> = {
  PUBLISHED: 'bg-emerald-50 text-[#006B46] border-emerald-200',
  DRAFT: 'bg-amber-50 text-amber-800 border-amber-200',
  ARCHIVED: 'bg-slate-100 text-slate-600 border-slate-200',
};

export function StatusBadge({ status }: StatusBadgeProps) {
  return (
    <span
      className={`inline-flex items-center rounded-full border px-2.5 py-0.5 text-xs font-medium ${STATUS_STYLES[status]}`}
    >
      {routeStatusLabel(status)}
    </span>
  );
}
