import { useEffect, useState, type FormEvent } from 'react';
import { AlertCircle, X } from 'lucide-react';
import type { AdminRouteDto, RouteInputDto, RouteStatus } from '../api/types';
import { hhmmToMinutes, minutesToHHmm } from '../utils/formatters';

interface RouteFormModalProps {
  open: boolean;
  initialRoute: AdminRouteDto | null;
  submitting: boolean;
  errorMessage: string | null;
  onSubmit: (input: RouteInputDto) => Promise<void>;
  onClose: () => void;
}

interface FormState {
  routeNo: string;
  name: string;
  type: string;
  operator: string;
  fareVnd: string;
  headwayMin: string;
  headwayMax: string;
  startTime: string;
  endTime: string;
  timeOfTrip: string;
  totalTrip: string;
  timetableIn: string;
  timetableOut: string;
  status: RouteStatus;
}

function buildInitialState(route: AdminRouteDto | null): FormState {
  if (!route) {
    return {
      routeNo: '',
      name: '',
      type: 'Phổ thông - Có trợ giá',
      operator: '',
      fareVnd: '5000',
      headwayMin: '10',
      headwayMax: '15',
      startTime: '05:00',
      endTime: '20:30',
      timeOfTrip: '45',
      totalTrip: '100',
      timetableIn: '05:00 - 20:30',
      timetableOut: '05:00 - 20:30',
      status: 'DRAFT',
    };
  }

  return {
    routeNo: route.routeNo,
    name: route.name,
    type: route.type,
    operator: route.operator,
    fareVnd: String(route.fareVnd),
    headwayMin: String(route.headwayMin),
    headwayMax: String(route.headwayMax),
    startTime: minutesToHHmm(route.startMinutes),
    endTime: minutesToHHmm(route.endMinutes),
    timeOfTrip: route.timeOfTrip,
    totalTrip: route.totalTrip,
    timetableIn: route.timetableIn,
    timetableOut: route.timetableOut,
    status: route.status,
  };
}

const INPUT_CLASS =
  'w-full rounded-xl border border-[#BCCABC] bg-white px-3 py-2 text-sm text-[#161D17] outline-none transition focus:border-[#0CA656] focus:ring-2 focus:ring-[#0CA656]/20';

export function RouteFormModal({
  open,
  initialRoute,
  submitting,
  errorMessage,
  onSubmit,
  onClose,
}: RouteFormModalProps) {
  const [form, setForm] = useState<FormState>(() => buildInitialState(initialRoute));
  const [localError, setLocalError] = useState<string | null>(null);

  useEffect(() => {
    if (open) {
      setForm(buildInitialState(initialRoute));
      setLocalError(null);
    }
  }, [open, initialRoute]);

  if (!open) return null;

  const updateField = <K extends keyof FormState>(field: K, value: FormState[K]) => {
    setForm((prev) => ({ ...prev, [field]: value }));
  };

  const handleSubmit = async (event: FormEvent) => {
    event.preventDefault();
    setLocalError(null);

    const routeNo = form.routeNo.trim();
    const name = form.name.trim();
    const type = form.type.trim();
    const operator = form.operator.trim();
    const isPublished = form.status === 'PUBLISHED';

    const rawFare = form.fareVnd.trim();
    const rawHeadwayMin = form.headwayMin.trim();
    const rawHeadwayMax = form.headwayMax.trim();

    const fareVnd = rawFare === '' ? (isPublished ? Number.NaN : 0) : Number(rawFare);
    const headwayMin =
      rawHeadwayMin === '' ? (isPublished ? Number.NaN : 0) : Number(rawHeadwayMin);
    const headwayMax =
      rawHeadwayMax === '' ? (isPublished ? Number.NaN : 0) : Number(rawHeadwayMax);
    const startMinutes = hhmmToMinutes(form.startTime);
    const endMinutes = hhmmToMinutes(form.endTime);
    const timeOfTrip = form.timeOfTrip.trim();

    if (!routeNo || !name) {
      setLocalError('Nhập số hiệu và tên tuyến.');
      return;
    }

    if (isPublished) {
      if (!operator) {
        setLocalError('Nhập đơn vị vận hành khi phát hành.');
        return;
      }
      if (!Number.isInteger(fareVnd) || fareVnd <= 0) {
        setLocalError('Giá vé phải > 0 khi phát hành.');
        return;
      }
      if (
        !Number.isInteger(headwayMin) ||
        !Number.isInteger(headwayMax) ||
        headwayMin <= 0 ||
        headwayMax < headwayMin
      ) {
        setLocalError('Giãn cách không hợp lệ.');
        return;
      }
      if (endMinutes <= startMinutes) {
        setLocalError('Giờ kết thúc phải sau giờ bắt đầu.');
        return;
      }
      if (!/^\d+(?:\s*-\s*\d+)?$/.test(timeOfTrip)) {
        setLocalError('Thời gian chuyến không hợp lệ (35 hoặc 40-50).');
        return;
      }
    } else {
      if (!Number.isInteger(fareVnd) || fareVnd < 0) {
        setLocalError('Giá vé phải >= 0.');
        return;
      }
      if (
        !Number.isInteger(headwayMin) ||
        !Number.isInteger(headwayMax) ||
        headwayMin < 0 ||
        headwayMax < headwayMin
      ) {
        setLocalError('Giãn cách không hợp lệ.');
        return;
      }
      if (startMinutes < 0 || startMinutes > 1440 || endMinutes < 0 || endMinutes > 1440) {
        setLocalError('Giờ hoạt động không hợp lệ.');
        return;
      }
    }

    await onSubmit({
      routeNo,
      name,
      type: type || 'Phổ thông - Có trợ giá',
      operator,
      fareVnd,
      headwayMin,
      headwayMax,
      startMinutes,
      endMinutes,
      timeOfTrip,
      totalTrip: form.totalTrip.trim(),
      timetableIn: form.timetableIn.trim(),
      timetableOut: form.timetableOut.trim(),
      status: form.status,
    });
  };

  const displayError = localError ?? errorMessage;

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center bg-[#161D17]/45 p-4"
      role="dialog"
      aria-modal="true"
      aria-labelledby="route-modal-title"
    >
      <div className="flex max-h-[90vh] w-full max-w-2xl flex-col rounded-3xl border border-[#BCCABC]/80 bg-white shadow-xl">
        <div className="flex items-center justify-between border-b border-[#E3EAE0] px-6 py-4">
          <h2 id="route-modal-title" className="text-base font-semibold text-[#161D17]">
            {initialRoute ? `Sửa tuyến ${initialRoute.routeNo}` : 'Tạo tuyến mới'}
          </h2>
          <button
            type="button"
            onClick={onClose}
            aria-label="Đóng biểu mẫu tuyến"
            className="rounded-full p-1 text-[#6D7B6E] hover:bg-[#EEF6EB] hover:text-[#161D17]"
          >
            <X className="h-5 w-5" />
          </button>
        </div>

        <form onSubmit={handleSubmit} className="flex-1 overflow-y-auto px-6 py-5">
          {displayError && (
            <div
              role="alert"
              className="mb-4 flex items-start gap-2 rounded-2xl border border-red-200 bg-red-50 px-3.5 py-2.5 text-sm text-[#BA1A1A]"
            >
              <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" />
              <span>{displayError}</span>
            </div>
          )}

          <div className="grid grid-cols-1 gap-3.5 sm:grid-cols-2">
            <div>
              <label htmlFor="route-no" className="mb-1 block text-xs font-medium text-[#3D4A3F]">
                Số hiệu tuyến *
              </label>
              <input
                id="route-no"
                type="text"
                value={form.routeNo}
                onChange={(e) => updateField('routeNo', e.target.value)}
                placeholder="01, D4, 150"
                className={INPUT_CLASS}
              />
            </div>

            <div>
              <label
                htmlFor="route-status"
                className="mb-1 block text-xs font-medium text-[#3D4A3F]"
              >
                Trạng thái *
              </label>
              <select
                id="route-status"
                value={form.status}
                onChange={(e) => updateField('status', e.target.value as RouteStatus)}
                className={INPUT_CLASS}
              >
                <option value="DRAFT">Bản nháp</option>
                <option value="PUBLISHED">Đang phát hành</option>
                <option value="ARCHIVED">Lưu trữ</option>
              </select>
            </div>

            <div className="sm:col-span-2">
              <label htmlFor="route-name" className="mb-1 block text-xs font-medium text-[#3D4A3F]">
                Tên tuyến *
              </label>
              <input
                id="route-name"
                type="text"
                value={form.name}
                onChange={(e) => updateField('name', e.target.value)}
                placeholder="Bến Thành - Chợ Lớn"
                className={INPUT_CLASS}
              />
            </div>

            <div>
              <label htmlFor="route-type" className="mb-1 block text-xs font-medium text-[#3D4A3F]">
                Loại hình
              </label>
              <input
                id="route-type"
                list="route-type-presets"
                type="text"
                value={form.type}
                onChange={(e) => updateField('type', e.target.value)}
                className={INPUT_CLASS}
              />
              <datalist id="route-type-presets">
                <option value="Phổ thông - Có trợ giá" />
                <option value="Phổ thông - Không trợ giá" />
                <option value="Phổ thông - VinBus" />
                <option value="Công nhân - Có trợ giá" />
              </datalist>
            </div>

            <div>
              <label
                htmlFor="route-operator"
                className="mb-1 block text-xs font-medium text-[#3D4A3F]"
              >
                Đơn vị vận hành *
              </label>
              <input
                id="route-operator"
                type="text"
                value={form.operator}
                onChange={(e) => updateField('operator', e.target.value)}
                placeholder="SaigonBus"
                className={INPUT_CLASS}
              />
            </div>

            <div>
              <label htmlFor="route-fare" className="mb-1 block text-xs font-medium text-[#3D4A3F]">
                Giá vé (VNĐ) *
              </label>
              <input
                id="route-fare"
                type="number"
                min={0}
                step={1}
                value={form.fareVnd}
                onChange={(e) => updateField('fareVnd', e.target.value)}
                className={INPUT_CLASS}
              />
            </div>

            <div className="grid grid-cols-2 gap-2">
              <div>
                <label
                  htmlFor="route-headway-min"
                  className="mb-1 block text-xs font-medium text-[#3D4A3F]"
                >
                  Giãn cách min (phút)
                </label>
                <input
                  id="route-headway-min"
                  type="number"
                  min={0}
                  value={form.headwayMin}
                  onChange={(e) => updateField('headwayMin', e.target.value)}
                  className={INPUT_CLASS}
                />
              </div>
              <div>
                <label
                  htmlFor="route-headway-max"
                  className="mb-1 block text-xs font-medium text-[#3D4A3F]"
                >
                  Giãn cách max (phút)
                </label>
                <input
                  id="route-headway-max"
                  type="number"
                  min={0}
                  value={form.headwayMax}
                  onChange={(e) => updateField('headwayMax', e.target.value)}
                  className={INPUT_CLASS}
                />
              </div>
            </div>

            <div>
              <label
                htmlFor="route-start-time"
                className="mb-1 block text-xs font-medium text-[#3D4A3F]"
              >
                Giờ bắt đầu
              </label>
              <input
                id="route-start-time"
                type="time"
                value={form.startTime}
                onChange={(e) => updateField('startTime', e.target.value)}
                className={INPUT_CLASS}
              />
            </div>

            <div>
              <label
                htmlFor="route-end-time"
                className="mb-1 block text-xs font-medium text-[#3D4A3F]"
              >
                Giờ kết thúc
              </label>
              <input
                id="route-end-time"
                type="time"
                value={form.endTime}
                onChange={(e) => updateField('endTime', e.target.value)}
                className={INPUT_CLASS}
              />
            </div>

            <div>
              <label
                htmlFor="route-time-of-trip"
                className="mb-1 block text-xs font-medium text-[#3D4A3F]"
              >
                Thời gian chuyến (phút)
              </label>
              <input
                id="route-time-of-trip"
                type="text"
                value={form.timeOfTrip}
                onChange={(e) => updateField('timeOfTrip', e.target.value)}
                placeholder="35"
                className={INPUT_CLASS}
              />
            </div>

            <div>
              <label
                htmlFor="route-total-trip"
                className="mb-1 block text-xs font-medium text-[#3D4A3F]"
              >
                Chuyến / ngày
              </label>
              <input
                id="route-total-trip"
                type="text"
                value={form.totalTrip}
                onChange={(e) => updateField('totalTrip', e.target.value)}
                placeholder="120"
                className={INPUT_CLASS}
              />
            </div>

            <div>
              <label
                htmlFor="route-timetable-in"
                className="mb-1 block text-xs font-medium text-[#3D4A3F]"
              >
                Giờ chiều đi
              </label>
              <input
                id="route-timetable-in"
                type="text"
                value={form.timetableIn}
                onChange={(e) => updateField('timetableIn', e.target.value)}
                placeholder="05:00 - 20:30"
                className={INPUT_CLASS}
              />
            </div>

            <div>
              <label
                htmlFor="route-timetable-out"
                className="mb-1 block text-xs font-medium text-[#3D4A3F]"
              >
                Giờ chiều về
              </label>
              <input
                id="route-timetable-out"
                type="text"
                value={form.timetableOut}
                onChange={(e) => updateField('timetableOut', e.target.value)}
                placeholder="05:00 - 20:30"
                className={INPUT_CLASS}
              />
            </div>
          </div>

          <div className="mt-6 flex items-center justify-end gap-2 border-t border-[#E3EAE0] pt-4">
            <button
              type="button"
              onClick={onClose}
              disabled={submitting}
              className="rounded-full border border-[#BCCABC] bg-white px-4 py-2 text-sm font-medium text-[#3D4A3F] hover:bg-[#EEF6EB]"
            >
              Huỷ
            </button>
            <button
              type="submit"
              disabled={submitting}
              className="rounded-full bg-[#0CA656] px-5 py-2 text-sm font-semibold text-white hover:bg-[#0A8F49] disabled:opacity-60"
            >
              {submitting ? 'Đang lưu...' : initialRoute ? 'Lưu thay đổi' : 'Tạo tuyến'}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
}
