import { Link } from 'react-router-dom';
import { AlertTriangle } from 'lucide-react';
import type { StopRouteRefDto } from '../../api/types';
import { directionLabel } from '../../utils/formatters';
import { ConfirmDialog } from '../ConfirmDialog';

interface StopConflictModalProps {
  routes: StopRouteRefDto[] | null;
  message: string | null;
  onClose: () => void;
}

export function StopConflictModal({
  routes,
  message,
  onClose,
}: StopConflictModalProps) {
  return (
    <ConfirmDialog
      open={routes !== null}
      title="Không thể xoá trạm đang được sử dụng"
      hideConfirm
      cancelLabel="Đóng"
      onClose={onClose}
    >
      <div className="flex items-start gap-2 rounded-2xl border border-amber-200 bg-amber-50 p-3 text-amber-900">
        <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0 text-amber-600" />
        <p>{message ?? 'Trạm đang thuộc các tuyến sau:'}</p>
      </div>

      {routes && routes.length > 0 && (
        <ul className="max-h-48 space-y-1.5 overflow-y-auto">
          {routes.map((ref) => (
            <li
              key={`${ref.routeId}-${ref.direction}`}
              className="flex items-center justify-between rounded-2xl border border-surface-high px-3.5 py-2 text-sm"
            >
              <span className="font-medium text-ink">
                Tuyến {ref.routeNo} — {directionLabel(ref.direction)}
              </span>
              <Link
                to={`/directions?routeId=${ref.routeId}&direction=${ref.direction}`}
                className="text-xs font-semibold text-brand hover:underline"
              >
                Mở lộ trình
              </Link>
            </li>
          ))}
        </ul>
      )}
    </ConfirmDialog>
  );
}
