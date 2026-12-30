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
      setLocalError('Số hiệu tuyến và tên tuyến không được để trống.');
      return;
    }

    if (isPublished) {
      if (!operator) {
        setLocalError('Đơn vị vận hành không được để trống khi xuất bản.');
        return;
      }
      if (!Number.isInteger(fareVnd) || fareVnd <= 0) {
        setLocalError('Giá vé phải là số nguyên lớn hơn 0 khi xuất bản.');
        return;
      }
      if (
        !Number.isInteger(headwayMin) ||
        !Number.isInteger(headwayMax) ||
        headwayMin <= 0 ||
        headwayMax < headwayMin
      ) {
        setLocalError('Giãn cách phải là số nguyên dương và tối đa >= tối thiểu.');
        return;
      }
      if (endMinutes <= startMinutes) {
        setLocalError('Giờ kết thúc phải sau giờ bắt đầu.');
        return;
      }
      if (!/^\d+(?:\s*-\s*\d+)?$/.test(timeOfTrip)) {
        setLocalError('Thời gian chuyến không hợp lệ (VD: 35 hoặc 40-50).');
        return;
      }
    } else {
      if (!Number.isInteger(fareVnd) || fareVnd < 0) {
        setLocalError('Giá vé phải là số nguyên >= 0.');
        return;
      }
      if (
        !Number.isInteger(headwayMin) ||
        !Number.isInteger(headwayMax) ||
        headwayMin < 0 ||
        headwayMax < headwayMin
      ) {
        setLocalError('Giãn cách phải là số nguyên >= 0 và tối đa >= tối thiểu.');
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
      className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/45 p-4"
      role="dialog"
      aria-modal="true"
      aria-labelledby="route-modal-title"
    >
      <div className="flex max-h-[90vh] w-full max-w-2xl flex-col rounded-2xl border border-slate-200 bg-white shadow-xl">
        <div className="flex items-center justify-between border-b border-slate-100 px-6 py-4">
          <h2 id="route-modal-title" className="text-lg font-semibold text-slate-900">
            {initialRoute ? `Chỉnh sửa Tuyến ${initialRoute.routeNo}` : 'Tạo Tuyến mới'}
          </h2>
          <button
            type="button"
            onClick={onClose}
            aria-label="Đóng biểu mẫu tuyến"
            className="rounded-lg p-1 text-slate-400 hover:bg-slate-100 hover:text-slate-600"
          >
            <X className="h-5 w-5" />
          </button>
        </div>

        <form onSubmit={handleSubmit} className="flex-1 overflow-y-auto px-6 py-5">
          {displayError && (
            <div
              role="alert"
              className="mb-4 flex items-start gap-2 rounded-xl border border-red-200 bg-red-50 px-3.5 py-2.5 text-sm text-[#BA1A1A]"
            >
              <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" />
              <span>{displayError}</span>
            </div>
          )}

          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
            <div>
              <label htmlFor="route-no" className="mb-1 block text-xs font-medium text-slate-700">
                Số hiệu tuyến *
              </label>
              <input
                id="route-no"
                type="text"
                value={form.routeNo}
                onChange={(e) => updateField('routeNo', e.target.value)}
                placeholder="VD: 01, D4, 150"
                className="w-full rounded-xl border border-slate-300 px-3 py-2 text-sm outline-none focus:border-[#006B46] focus:ring-2 focus:ring-[#006B46]/20"
              />
            </div>

            <div>
              <label htmlFor="route-status" className="mb-1 block text-xs font-medium text-slate-700">
                Trạng thái *
              </label>
              <select
                id="route-status"
                value={form.status}
                onChange={(e) => updateField('status', e.target.value as RouteStatus)}
                className="w-full rounded-xl border border-slate-300 bg-white px-3 py-2 text-sm outline-none focus:border-[#006B46] focus:ring-2 focus:ring-[#006B46]/20"
              >
                <option value="DRAFT">Bản nháp (DRAFT)</option>
                <option value="PUBLISHED">Đang phát hành (PUBLISHED)</option>
                <option value="ARCHIVED">Lưu trữ (ARCHIVED)</option>
              </select>
            </div>

            <div className="sm:col-span-2">
              <label htmlFor="route-name" className="mb-1 block text-xs font-medium text-slate-700">
                Tên tuyến *
              </label>
              <input
                id="route-name"
                type="text"
                value={form.name}
                onChange={(e) => updateField('name', e.target.value)}
                placeholder="VD: Bến Thành - Bến xe Chợ Lớn"
                className="w-full rounded-xl border border-slate-300 px-3 py-2 text-sm outline-none focus:border-[#006B46] focus:ring-2 focus:ring-[#006B46]/20"
              />
            </div>

            <div>
              <label htmlFor="route-type" className="mb-1 block text-xs font-medium text-slate-700">
                Loại hình tuyến
              </label>
              <input
                id="route-type"
                list="route-type-presets"
                type="text"
                value={form.type}
                onChange={(e) => updateField('type', e.target.value)}
                className="w-full rounded-xl border border-slate-300 px-3 py-2 text-sm outline-none focus:border-[#006B46] focus:ring-2 focus:ring-[#006B46]/20"
              />
              <datalist id="route-type-presets">
                <option value="Phổ thông - Có trợ giá" />
                <option value="Phổ thông - Không trợ giá" />
                <option value="Phổ thông - VinBus" />
                <option value="Công nhân - Có trợ giá" />
              </datalist>
            </div>

            <div>
              <label htmlFor="route-operator" className="mb-1 block text-xs font-medium text-slate-700">
                Đơn vị vận hành *
              </label>
              <input
                id="route-operator"
                type="text"
                value={form.operator}
                onChange={(e) => updateField('operator', e.target.value)}
                placeholder="VD: Công ty TNHH MTV Xe khách Sài Gòn"
                className="w-full rounded-xl border border-slate-300 px-3 py-2 text-sm outline-none focus:border-[#006B46] focus:ring-2 focus:ring-[#006B46]/20"
              />
            </div>

            <div>
              <label htmlFor="route-fare" className="mb-1 block text-xs font-medium text-slate-700">
                Giá vé (VNĐ) *
              </label>
              <input
                id="route-fare"
                type="number"
                min={0}
                step={1}
                value={form.fareVnd}
                onChange={(e) => updateField('fareVnd', e.target.value)}
                className="w-full rounded-xl border border-slate-300 px-3 py-2 text-sm outline-none focus:border-[#006B46] focus:ring-2 focus:ring-[#006B46]/20"
              />
            </div>

            <div className="grid grid-cols-2 gap-2">
              <div>
                <label
                  htmlFor="route-headway-min"
                  className="mb-1 block text-xs font-medium text-slate-700"
                >
                  Giãn cách min (phút)
                </label>
                <input
                  id="route-headway-min"
                  type="number"
                  min={0}
                  value={form.headwayMin}
                  onChange={(e) => updateField('headwayMin', e.target.value)}
                  className="w-full rounded-xl border border-slate-300 px-3 py-2 text-sm outline-none focus:border-[#006B46] focus:ring-2 focus:ring-[#006B46]/20"
                />
              </div>
              <div>
                <label
                  htmlFor="route-headway-max"
                  className="mb-1 block text-xs font-medium text-slate-700"
                >
                  Giãn cách max (phút)
                </label>
                <input
                  id="route-headway-max"
                  type="number"
                  min={0}
                  value={form.headwayMax}
                  onChange={(e) => updateField('headwayMax', e.target.value)}
                  className="w-full rounded-xl border border-slate-300 px-3 py-2 text-sm outline-none focus:border-[#006B46] focus:ring-2 focus:ring-[#006B46]/20"
                />
              </div>
            </div>

            <div>
              <label
                htmlFor="route-start-time"
                className="mb-1 block text-xs font-medium text-slate-700"
              >
                Giờ bắt đầu (HH:mm)
              </label>
              <input
                id="route-start-time"
                type="time"
                value={form.startTime}
                onChange={(e) => updateField('startTime', e.target.value)}
                className="w-full rounded-xl border border-slate-300 px-3 py-2 text-sm outline-none focus:border-[#006B46] focus:ring-2 focus:ring-[#006B46]/20"
              />
            </div>

            <div>
              <label
                htmlFor="route-end-time"
                className="mb-1 block text-xs font-medium text-slate-700"
              >
                Giờ kết thúc (HH:mm)
              </label>
              <input
                id="route-end-time"
                type="time"
                value={form.endTime}
                onChange={(e) => updateField('endTime', e.target.value)}
                className="w-full rounded-xl border border-slate-300 px-3 py-2 text-sm outline-none focus:border-[#006B46] focus:ring-2 focus:ring-[#006B46]/20"
              />
            </div>

            <div>
              <label
                htmlFor="route-time-of-trip"
                className="mb-1 block text-xs font-medium text-slate-700"
              >
                Thời gian chuyến (phút)
              </label>
              <input
                id="route-time-of-trip"
                type="text"
                value={form.timeOfTrip}
                onChange={(e) => updateField('timeOfTrip', e.target.value)}
                placeholder="VD: 35 hoặc 40-50"
                className="w-full rounded-xl border border-slate-300 px-3 py-2 text-sm outline-none focus:border-[#006B46] focus:ring-2 focus:ring-[#006B46]/20"
              />
            </div>

            <div>
              <label
                htmlFor="route-total-trip"
                className="mb-1 block text-xs font-medium text-slate-700"
              >
                Tổng số chuyến / ngày
              </label>
              <input
                id="route-total-trip"
                type="text"
                value={form.totalTrip}
                onChange={(e) => updateField('totalTrip', e.target.value)}
                placeholder="VD: 120"
                className="w-full rounded-xl border border-slate-300 px-3 py-2 text-sm outline-none focus:border-[#006B46] focus:ring-2 focus:ring-[#006B46]/20"
              />
            </div>

            <div>
              <label
                htmlFor="route-timetable-in"
                className="mb-1 block text-xs font-medium text-slate-700"
              >
                Biểu đồ giờ Chiều đi
              </label>
              <input
                id="route-timetable-in"
                type="text"
                value={form.timetableIn}
                onChange={(e) => updateField('timetableIn', e.target.value)}
                placeholder="VD: 05:00 - 20:30"
                className="w-full rounded-xl border border-slate-300 px-3 py-2 text-sm outline-none focus:border-[#006B46] focus:ring-2 focus:ring-[#006B46]/20"
              />
            </div>

            <div>
              <label
                htmlFor="route-timetable-out"
                className="mb-1 block text-xs font-medium text-slate-700"
              >
                Biểu đồ giờ Chiều về
              </label>
              <input
                id="route-timetable-out"
                type="text"
                value={form.timetableOut}
                onChange={(e) => updateField('timetableOut', e.target.value)}
                placeholder="VD: 05:00 - 20:30"
                className="w-full rounded-xl border border-slate-300 px-3 py-2 text-sm outline-none focus:border-[#006B46] focus:ring-2 focus:ring-[#006B46]/20"
              />
            </div>
          </div>

          <div className="mt-6 flex items-center justify-end gap-2 border-t border-slate-100 pt-4">
            <button
              type="button"
              onClick={onClose}
              disabled={submitting}
              className="rounded-xl border border-slate-200 bg-white px-4 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50"
            >
              Huỷ
            </button>
            <button
              type="submit"
              disabled={submitting}
              className="rounded-xl bg-[#006B46] px-4 py-2 text-sm font-semibold text-white hover:bg-[#005738] disabled:opacity-60"
            >
              {submitting ? 'Đang lưu...' : initialRoute ? 'Lưu thay đổi' : 'Tạo tuyến'}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
}
