import type { RouteStatus } from '../api/types';
import { routeStatusLabel } from '../utils/formatters';

interface StatusBadgeProps {
  status: RouteStatus;
}

const STATUS_STYLES: Record<RouteStatus, string> = {
  PUBLISHED: 'bg-[#BBEFC4]/55 text-[#1A4627] border-[#0CA656]/25',
  DRAFT: 'bg-amber-50 text-amber-800 border-amber-200',
  ARCHIVED: 'bg-[#E3EAE0] text-[#3D4A3F] border-[#BCCABC]',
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
