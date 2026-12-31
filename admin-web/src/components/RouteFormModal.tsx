import { useEffect, useState, type FormEvent } from 'react';
import type { AdminRouteDto, RouteInputDto, RouteStatus } from '../api/types';
import {
  buildRouteFormState,
  validateRouteForm,
  type RouteFormState,
} from '../utils/routeFormValidation';
import { FIELD_INPUT_CLASS, FormField } from './ui/FormField';
import { ModalShell } from './ui/ModalShell';
import { StatusBanner } from './ui/StatusBanner';

interface RouteFormModalProps {
  open: boolean;
  initialRoute: AdminRouteDto | null;
  submitting: boolean;
  errorMessage: string | null;
  onSubmit: (input: RouteInputDto) => Promise<void>;
  onClose: () => void;
}

const ROUTE_TYPE_PRESETS = [
  'Phổ thông - Có trợ giá',
  'Phổ thông - Không trợ giá',
  'Phổ thông - VinBus',
  'Công nhân - Có trợ giá',
] as const;

export function RouteFormModal({
  open,
  initialRoute,
  submitting,
  errorMessage,
  onSubmit,
  onClose,
}: RouteFormModalProps) {
  const [form, setForm] = useState<RouteFormState>(() => buildRouteFormState(initialRoute));
  const [localError, setLocalError] = useState<string | null>(null);

  useEffect(() => {
    if (open) {
      setForm(buildRouteFormState(initialRoute));
      setLocalError(null);
    }
  }, [open, initialRoute]);

  const updateField = <K extends keyof RouteFormState>(field: K, value: RouteFormState[K]) => {
    setForm((prev) => ({ ...prev, [field]: value }));
  };

  const handleSubmit = async (event: FormEvent) => {
    event.preventDefault();
    setLocalError(null);

    const validated = validateRouteForm(form);
    if (!validated.ok) {
      setLocalError(validated.error);
      return;
    }

    await onSubmit(validated.data);
  };

  const displayError = localError ?? errorMessage;

  return (
    <ModalShell
      open={open}
      title={initialRoute ? `Sửa tuyến ${initialRoute.routeNo}` : 'Tạo tuyến mới'}
      titleId="route-modal-title"
      closeLabel="Đóng biểu mẫu tuyến"
      maxWidthClass="max-w-2xl"
      panelClassName="flex max-h-[90vh] flex-col"
      onClose={onClose}
    >
      <form onSubmit={handleSubmit} className="flex-1 overflow-y-auto px-6 py-5">
        {displayError && (
          <StatusBanner variant="error" message={displayError} className="mb-4" />
        )}

        <div className="grid grid-cols-1 gap-3.5 sm:grid-cols-2">
          <FormField htmlFor="route-no" label="Số hiệu tuyến *">
            <input
              id="route-no"
              type="text"
              value={form.routeNo}
              onChange={(e) => updateField('routeNo', e.target.value)}
              placeholder="01, D4, 150"
              className={FIELD_INPUT_CLASS}
            />
          </FormField>

          <FormField htmlFor="route-status" label="Trạng thái *">
            <select
              id="route-status"
              value={form.status}
              onChange={(e) => updateField('status', e.target.value as RouteStatus)}
              className={FIELD_INPUT_CLASS}
            >
              <option value="DRAFT">Bản nháp</option>
              <option value="PUBLISHED">Đang phát hành</option>
              <option value="ARCHIVED">Lưu trữ</option>
            </select>
          </FormField>

          <FormField htmlFor="route-name" label="Tên tuyến *" className="sm:col-span-2">
            <input
              id="route-name"
              type="text"
              value={form.name}
              onChange={(e) => updateField('name', e.target.value)}
              placeholder="Bến Thành - Chợ Lớn"
              className={FIELD_INPUT_CLASS}
            />
          </FormField>

          <FormField htmlFor="route-type" label="Loại hình">
            <input
              id="route-type"
              list="route-type-presets"
              type="text"
              value={form.type}
              onChange={(e) => updateField('type', e.target.value)}
              className={FIELD_INPUT_CLASS}
            />
            <datalist id="route-type-presets">
              {ROUTE_TYPE_PRESETS.map((preset) => (
                <option key={preset} value={preset} />
              ))}
            </datalist>
          </FormField>

          <FormField htmlFor="route-operator" label="Đơn vị vận hành *">
            <input
              id="route-operator"
              type="text"
              value={form.operator}
              onChange={(e) => updateField('operator', e.target.value)}
              placeholder="SaigonBus"
              className={FIELD_INPUT_CLASS}
            />
          </FormField>

          <FormField htmlFor="route-fare" label="Giá vé (VNĐ) *">
            <input
              id="route-fare"
              type="number"
              min={0}
              step={1}
              value={form.fareVnd}
              onChange={(e) => updateField('fareVnd', e.target.value)}
              className={FIELD_INPUT_CLASS}
            />
          </FormField>

          <div className="grid grid-cols-2 gap-2">
            <FormField htmlFor="route-headway-min" label="Giãn cách min (phút)">
              <input
                id="route-headway-min"
                type="number"
                min={0}
                value={form.headwayMin}
                onChange={(e) => updateField('headwayMin', e.target.value)}
                className={FIELD_INPUT_CLASS}
              />
            </FormField>
            <FormField htmlFor="route-headway-max" label="Giãn cách max (phút)">
              <input
                id="route-headway-max"
                type="number"
                min={0}
                value={form.headwayMax}
                onChange={(e) => updateField('headwayMax', e.target.value)}
                className={FIELD_INPUT_CLASS}
              />
            </FormField>
          </div>

          <FormField htmlFor="route-start-time" label="Giờ bắt đầu">
            <input
              id="route-start-time"
              type="time"
              value={form.startTime}
              onChange={(e) => updateField('startTime', e.target.value)}
              className={FIELD_INPUT_CLASS}
            />
          </FormField>

          <FormField htmlFor="route-end-time" label="Giờ kết thúc">
            <input
              id="route-end-time"
              type="time"
              value={form.endTime}
              onChange={(e) => updateField('endTime', e.target.value)}
              className={FIELD_INPUT_CLASS}
            />
          </FormField>

          <FormField htmlFor="route-time-of-trip" label="Thời gian chuyến (phút)">
            <input
              id="route-time-of-trip"
              type="text"
              value={form.timeOfTrip}
              onChange={(e) => updateField('timeOfTrip', e.target.value)}
              placeholder="35"
              className={FIELD_INPUT_CLASS}
            />
          </FormField>

          <FormField htmlFor="route-total-trip" label="Chuyến / ngày">
            <input
              id="route-total-trip"
              type="text"
              value={form.totalTrip}
              onChange={(e) => updateField('totalTrip', e.target.value)}
              placeholder="120"
              className={FIELD_INPUT_CLASS}
            />
          </FormField>

          <FormField htmlFor="route-timetable-in" label="Giờ chiều đi">
            <input
              id="route-timetable-in"
              type="text"
              value={form.timetableIn}
              onChange={(e) => updateField('timetableIn', e.target.value)}
              placeholder="05:00 - 20:30"
              className={FIELD_INPUT_CLASS}
            />
          </FormField>

          <FormField htmlFor="route-timetable-out" label="Giờ chiều về">
            <input
              id="route-timetable-out"
              type="text"
              value={form.timetableOut}
              onChange={(e) => updateField('timetableOut', e.target.value)}
              placeholder="05:00 - 20:30"
              className={FIELD_INPUT_CLASS}
            />
          </FormField>
        </div>

        <div className="mt-6 flex items-center justify-end gap-2 border-t border-surface-high pt-4">
          <button
            type="button"
            onClick={onClose}
            disabled={submitting}
            className="rounded-full border border-outline bg-white px-4 py-2 text-sm font-medium text-ink-muted hover:bg-surface-low"
          >
            Huỷ
          </button>
          <button
            type="submit"
            disabled={submitting}
            className="rounded-full bg-brand px-5 py-2 text-sm font-semibold text-white hover:bg-brand-hover disabled:opacity-60"
          >
            {submitting ? 'Đang lưu...' : initialRoute ? 'Lưu thay đổi' : 'Tạo tuyến'}
          </button>
        </div>
      </form>
    </ModalShell>
  );
}
