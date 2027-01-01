import type { FormEvent } from 'react';
import { Link } from 'react-router-dom';
import { Save, Trash2, X } from 'lucide-react';
import type { AdminStopDto } from '../../api/types';
import { directionLabel } from '../../utils/formatters';
import type { StopFormState } from '../../utils/stopForm';
import { Card } from '../ui/Card';
import { FIELD_INPUT_COMPACT_CLASS, FormField } from '../ui/FormField';

interface StopInspectorPanelProps {
  isAddMode: boolean;
  selectedStop: AdminStopDto | null;
  form: StopFormState;
  saving: boolean;
  loadingDetail: boolean;
  onFieldChange: <K extends keyof StopFormState>(field: K, value: StopFormState[K]) => void;
  onSubmit: (event: FormEvent) => void;
  onRequestDelete: () => void;
  onClose: () => void;
}

export function StopInspectorPanel({
  isAddMode,
  selectedStop,
  form,
  saving,
  loadingDetail,
  onFieldChange,
  onSubmit,
  onRequestDelete,
  onClose,
}: StopInspectorPanelProps) {
  return (
    <Card className="shrink-0 overflow-y-auto p-3.5">
      <form onSubmit={onSubmit} className="space-y-2.5">
        <div className="flex items-center justify-between gap-2">
          <h2 className="text-sm font-bold text-ink">
            {isAddMode ? 'Trạm mới' : `Trạm #${selectedStop?.id}`}
          </h2>
          <div className="flex items-center gap-1.5">
            {!isAddMode && selectedStop && (
              <button
                type="button"
                onClick={onRequestDelete}
                className="inline-flex items-center gap-1 rounded-full border border-red-200 px-2.5 py-1 text-xs font-medium text-danger hover:bg-red-50"
              >
                <Trash2 className="h-3.5 w-3.5" />
                <span>Xoá trạm</span>
              </button>
            )}
            <button
              type="button"
              aria-label="Đóng chi tiết trạm"
              onClick={onClose}
              className="rounded-full p-1 text-ink-subtle hover:bg-surface-low"
            >
              <X className="h-4 w-4" />
            </button>
          </div>
        </div>

        <FormField htmlFor="stop-name" label="Tên trạm *">
          <input
            id="stop-name"
            type="text"
            value={form.name}
            onChange={(e) => onFieldChange('name', e.target.value)}
            placeholder="Bến Thành"
            className={FIELD_INPUT_COMPACT_CLASS}
          />
        </FormField>

        <FormField htmlFor="stop-address" label="Địa chỉ">
          <input
            id="stop-address"
            type="text"
            value={form.address}
            onChange={(e) => onFieldChange('address', e.target.value)}
            placeholder="Lê Lợi, Quận 1"
            className={FIELD_INPUT_COMPACT_CLASS}
          />
        </FormField>

        <div className="grid grid-cols-2 gap-2.5">
          <FormField htmlFor="stop-lat" label="Vĩ độ (lat)">
            <input
              id="stop-lat"
              type="number"
              step="any"
              value={form.lat}
              onChange={(e) => onFieldChange('lat', e.target.value)}
              className={FIELD_INPUT_COMPACT_CLASS}
            />
          </FormField>
          <FormField htmlFor="stop-lng" label="Kinh độ (lng)">
            <input
              id="stop-lng"
              type="number"
              step="any"
              value={form.lng}
              onChange={(e) => onFieldChange('lng', e.target.value)}
              className={FIELD_INPUT_COMPACT_CLASS}
            />
          </FormField>
        </div>

        <button
          type="submit"
          disabled={saving}
          className="inline-flex w-full items-center justify-center gap-2 rounded-full bg-brand px-4 py-2 text-sm font-semibold text-white hover:bg-brand-hover disabled:opacity-60"
        >
          <Save className="h-4 w-4" />
          <span>
            {saving ? 'Đang lưu...' : isAddMode ? 'Tạo trạm mới' : 'Lưu thay đổi'}
          </span>
        </button>

        {!isAddMode && selectedStop && (
          <div className="border-t border-surface-high pt-2.5">
            <div className="mb-1.5 text-xs font-semibold text-ink-muted">Tuyến đi qua</div>
            {loadingDetail ? (
              <div className="text-xs text-ink-muted/80">Đang tải...</div>
            ) : !selectedStop.routeRefs || selectedStop.routeRefs.length === 0 ? (
              <div className="text-xs text-ink-muted/80">Chưa có tuyến.</div>
            ) : (
              <div className="flex flex-wrap gap-1.5">
                {selectedStop.routeRefs.map((ref) => (
                  <Link
                    key={`${ref.routeId}-${ref.direction}`}
                    to={`/directions?routeId=${ref.routeId}&direction=${ref.direction}`}
                    className="inline-flex items-center gap-1 rounded-full bg-brand px-2.5 py-0.5 text-xs font-semibold text-white hover:bg-brand-hover"
                  >
                    <span>Tuyến {ref.routeNo}</span>
                    <span className="text-white/80">· {directionLabel(ref.direction)}</span>
                  </Link>
                ))}
              </div>
            )}
          </div>
        )}
      </form>
    </Card>
  );
}
