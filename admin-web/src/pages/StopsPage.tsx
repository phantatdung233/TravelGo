import { useCallback, useEffect, useRef, useState, type FormEvent } from 'react';
import { Link } from 'react-router-dom';
import {
  AlertCircle,
  AlertTriangle,
  ChevronLeft,
  ChevronRight,
  MapPin,
  Plus,
  Save,
  Search,
  Trash2,
  X,
} from 'lucide-react';
import { isApiError } from '../api/client';
import type { AdminStopDto, LatLng, StopRouteRefDto } from '../api/types';
import { ConfirmDialog } from '../components/ConfirmDialog';
import { StopsMap } from '../components/StopsMap';
import { useApiClient } from '../context/ApiContext';
import { directionLabel } from '../utils/formatters';

interface StopFormState {
  name: string;
  address: string;
  lat: string;
  lng: string;
}

const EMPTY_FORM: StopFormState = {
  name: '',
  address: '',
  lat: '10.776900',
  lng: '106.700900',
};

const PAGE_SIZE_OPTIONS = [
  { value: 200, label: '200 / trang' },
  { value: 500, label: '500 / trang' },
  { value: 1000, label: '1000 / trang' },
  { value: 5000, label: 'Tất cả (5000)' },
] as const;

export function StopsPage() {
  const api = useApiClient();
  const [stops, setStops] = useState<AdminStopDto[]>([]);
  const [total, setTotal] = useState(0);
  const [loading, setLoading] = useState(true);
  const [searchQuery, setSearchQuery] = useState('');
  const [debouncedQuery, setDebouncedQuery] = useState('');
  const [pageSize, setPageSize] = useState<number>(200);
  const [page, setPage] = useState<number>(0);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  const [isAddMode, setIsAddMode] = useState(false);
  const [selectedStop, setSelectedStop] = useState<AdminStopDto | null>(null);
  const [loadingDetail, setLoadingDetail] = useState(false);
  const [form, setForm] = useState<StopFormState>(EMPTY_FORM);
  const [saving, setSaving] = useState(false);

  const [confirmDeleteOpen, setConfirmDeleteOpen] = useState(false);
  const [deleting, setDeleting] = useState(false);
  const [conflictRoutes, setConflictRoutes] = useState<StopRouteRefDto[] | null>(null);
  const [conflictMessage, setConflictMessage] = useState<string | null>(null);

  const requestIdRef = useRef(0);
  const detailRequestIdRef = useRef(0);

  useEffect(() => {
    if (searchQuery === debouncedQuery) return;
    const timer = window.setTimeout(() => {
      setDebouncedQuery(searchQuery);
      setPage(0);
    }, 250);
    return () => window.clearTimeout(timer);
  }, [searchQuery, debouncedQuery]);

  const fetchStops = useCallback(async () => {
    const reqId = ++requestIdRef.current;
    setLoading(true);
    setError(null);
    try {
      const result = await api.listStops({
        q: debouncedQuery.trim() || undefined,
        limit: pageSize,
        offset: page * pageSize,
      });
      if (reqId !== requestIdRef.current) return;
      setStops(result.items);
      setTotal(result.total);
    } catch (err) {
      if (reqId !== requestIdRef.current) return;
      setError(isApiError(err) ? err.message : 'Không thể tải danh sách trạm.');
    } finally {
      if (reqId === requestIdRef.current) {
        setLoading(false);
      }
    }
  }, [api, debouncedQuery, pageSize, page]);

  useEffect(() => {
    void fetchStops();
  }, [fetchStops]);

  const handleSelectStop = useCallback(
    async (stop: AdminStopDto) => {
      const reqId = ++detailRequestIdRef.current;
      setIsAddMode(false);
      setSelectedStop(stop);
      setForm({
        name: stop.name,
        address: stop.address,
        lat: String(stop.lat),
        lng: String(stop.lng),
      });
      setError(null);
      setLoadingDetail(true);
      try {
        const detail = await api.getStop(stop.id);
        if (reqId !== detailRequestIdRef.current) return;
        setSelectedStop(detail);
        setForm({
          name: detail.name,
          address: detail.address,
          lat: String(detail.lat),
          lng: String(detail.lng),
        });
      } catch (err) {
        if (reqId !== detailRequestIdRef.current) return;
        setError(isApiError(err) ? err.message : 'Không thể tải chi tiết trạm.');
      } finally {
        if (reqId === detailRequestIdRef.current) {
          setLoadingDetail(false);
        }
      }
    },
    [api],
  );

  const handleStartAddMode = () => {
    detailRequestIdRef.current += 1;
    setLoadingDetail(false);
    setIsAddMode(true);
    setSelectedStop(null);
    setForm(EMPTY_FORM);
    setError(null);
    setNotice(null);
  };

  const handleCancelAddMode = () => {
    setIsAddMode(false);
  };

  const handleMapClick = useCallback((position: LatLng) => {
    setForm((prev) => ({
      ...prev,
      lat: String(position.lat),
      lng: String(position.lng),
    }));
  }, []);

  const handleDragPositionChange = useCallback((position: LatLng) => {
    setForm((prev) => ({
      ...prev,
      lat: String(position.lat),
      lng: String(position.lng),
    }));
  }, []);

  const handleSaveStop = async (event: FormEvent) => {
    event.preventDefault();
    setError(null);
    setNotice(null);

    const name = form.name.trim();
    const address = form.address.trim();
    const latText = form.lat.trim();
    const lngText = form.lng.trim();

    if (!name) {
      setError('Tên trạm không được để trống.');
      return;
    }
    if (latText === '' || lngText === '') {
      setError('Toạ độ vĩ độ / kinh độ không được để trống.');
      return;
    }
    const lat = Number(latText);
    const lng = Number(lngText);
    if (!Number.isFinite(lat) || !Number.isFinite(lng)) {
      setError('Toạ độ vĩ độ / kinh độ không hợp lệ.');
      return;
    }

    setSaving(true);
    try {
      if (isAddMode || !selectedStop) {
        const created = await api.createStop({ name, address, lat, lng });
        setIsAddMode(false);
        setSelectedStop(created);
        setForm({
          name: created.name,
          address: created.address,
          lat: String(created.lat),
          lng: String(created.lng),
        });
        setNotice(`Đã tạo trạm mới "${created.name}" (#${created.id}).`);
      } else {
        const updated = await api.updateStop(selectedStop.id, {
          name,
          address,
          lat,
          lng,
        });
        setSelectedStop((prev) => ({
          ...updated,
          routeRefs: updated.routeRefs ?? prev?.routeRefs,
        }));
        setNotice(`Đã cập nhật trạm "${updated.name}" (#${updated.id}).`);
      }
      await fetchStops();
    } catch (err) {
      setError(isApiError(err) ? err.message : 'Không thể lưu thông tin trạm.');
    } finally {
      setSaving(false);
    }
  };

  const handleConfirmDelete = async () => {
    if (!selectedStop) return;
    setDeleting(true);
    setError(null);
    try {
      await api.deleteStop(selectedStop.id);
      detailRequestIdRef.current += 1;
      setNotice(`Đã xoá trạm "${selectedStop.name}" (#${selectedStop.id}).`);
      setConfirmDeleteOpen(false);
      setSelectedStop(null);
      await fetchStops();
    } catch (err) {
      setConfirmDeleteOpen(false);
      if (isApiError(err) && err.status === 409 && err.code === 'STOP_IN_USE') {
        setConflictMessage(err.message);
        setConflictRoutes(err.referencingRoutes ?? []);
      } else {
        setError(isApiError(err) ? err.message : 'Không thể xoá trạm.');
      }
    } finally {
      setDeleting(false);
    }
  };

  const latTrimmed = form.lat.trim();
  const lngTrimmed = form.lng.trim();
  const parsedLat = latTrimmed === '' ? Number.NaN : Number(latTrimmed);
  const parsedLng = lngTrimmed === '' ? Number.NaN : Number(lngTrimmed);
  const activeDraftPosition: LatLng | null =
    (isAddMode || selectedStop !== null) &&
    Number.isFinite(parsedLat) &&
    Number.isFinite(parsedLng)
      ? { lat: parsedLat, lng: parsedLng }
      : null;

  const rangeStart = total === 0 || stops.length === 0 ? 0 : page * pageSize + 1;
  const rangeEnd = total === 0 || stops.length === 0 ? 0 : page * pageSize + stops.length;
  const hasPrevPage = page > 0;
  const hasNextPage = (page + 1) * pageSize < total;

  return (
    <div className="mx-auto max-w-7xl space-y-5">
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-slate-900">Trạm dừng</h1>
          <p className="text-sm text-slate-500">
            Tìm kiếm, chỉnh sửa toạ độ bằng kéo thả marker hoặc nhấp bản đồ để thêm trạm ({total}{' '}
            trạm).
          </p>
        </div>

        <button
          type="button"
          onClick={isAddMode ? handleCancelAddMode : handleStartAddMode}
          className={`inline-flex items-center justify-center gap-2 rounded-xl px-4 py-2.5 text-sm font-semibold transition-colors ${
            isAddMode
              ? 'border border-amber-300 bg-amber-50 text-amber-900 hover:bg-amber-100'
              : 'bg-[#006B46] text-white hover:bg-[#005738]'
          }`}
        >
          {isAddMode ? <X className="h-4 w-4" /> : <Plus className="h-4 w-4" />}
          <span>{isAddMode ? 'Thoát chế độ thêm trạm' : 'Thêm trạm'}</span>
        </button>
      </div>

      {notice && (
        <div
          role="status"
          className="flex items-center justify-between rounded-xl border border-emerald-200 bg-emerald-50 px-4 py-3 text-sm text-[#005738]"
        >
          <span>{notice}</span>
          <button
            type="button"
            onClick={() => setNotice(null)}
            className="text-xs font-medium underline"
          >
            Ẩn
          </button>
        </div>
      )}

      {error && (
        <div
          role="alert"
          className="flex items-start gap-2 rounded-xl border border-red-200 bg-red-50 px-4 py-3 text-sm text-[#BA1A1A]"
        >
          <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" />
          <span>{error}</span>
        </div>
      )}

      <div className="grid grid-cols-1 gap-5 lg:grid-cols-12">
        {/* Left column: Search + List + Inspector */}
        <div className="flex flex-col gap-4 lg:col-span-5">
          {/* Search + List */}
          <div className="flex flex-col overflow-hidden rounded-2xl border border-slate-200 bg-white">
            <div className="border-b border-slate-100 p-3">
              <div className="relative">
                <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" />
                <input
                  type="search"
                  aria-label="Tìm kiếm trạm"
                  value={searchQuery}
                  onChange={(e) => setSearchQuery(e.target.value)}
                  placeholder="Tìm theo tên hoặc địa chỉ trạm..."
                  className="w-full rounded-xl border border-slate-300 bg-white py-2 pl-9 pr-3 text-sm outline-none focus:border-[#006B46] focus:ring-2 focus:ring-[#006B46]/20"
                />
              </div>
            </div>

            <div className="max-h-64 divide-y divide-slate-100 overflow-y-auto">
              {loading ? (
                <div className="px-4 py-6 text-center text-sm text-slate-500">
                  Đang tải danh sách trạm...
                </div>
              ) : stops.length === 0 ? (
                <div className="px-4 py-6 text-center text-sm text-slate-500">
                  Không tìm thấy trạm nào phù hợp.
                </div>
              ) : (
                stops.map((stop) => {
                  const isSelected = !isAddMode && selectedStop?.id === stop.id;
                  return (
                    <button
                      key={stop.id}
                      type="button"
                      onClick={() => void handleSelectStop(stop)}
                      className={`flex w-full items-start justify-between gap-2 px-4 py-2.5 text-left transition-colors ${
                        isSelected
                          ? 'bg-emerald-50 text-[#005738]'
                          : 'hover:bg-slate-50 text-slate-800'
                      }`}
                    >
                      <div className="min-w-0">
                        <div className="truncate text-sm font-semibold">{stop.name}</div>
                        <div className="truncate text-xs text-slate-500">
                          {stop.address || 'Chưa có địa chỉ'}
                        </div>
                      </div>
                      <span className="shrink-0 rounded-md bg-slate-100 px-1.5 py-0.5 text-[11px] font-medium text-slate-600">
                        #{stop.id}
                      </span>
                    </button>
                  );
                })
              )}
            </div>
            <div className="border-t border-slate-100 bg-slate-50/70 px-3 py-2.5 space-y-2">
              <div className="flex flex-wrap items-center justify-between gap-2 text-xs text-slate-600">
                <span>
                  {total === 0
                    ? 'Đang hiển thị 0 / 0 trạm'
                    : `Đang hiển thị ${rangeStart}–${rangeEnd} / ${total} trạm`}
                </span>
                <select
                  aria-label="Số trạm mỗi trang"
                  value={pageSize}
                  onChange={(e) => {
                    setPageSize(Number(e.target.value));
                    setPage(0);
                  }}
                  className="rounded-lg border border-slate-300 bg-white px-2 py-1 text-xs font-medium text-slate-700 outline-none focus:border-[#006B46]"
                >
                  {PAGE_SIZE_OPTIONS.map((opt) => (
                    <option key={opt.value} value={opt.value}>
                      {opt.label}
                    </option>
                  ))}
                </select>
              </div>
              <div className="flex items-center justify-between gap-2">
                <button
                  type="button"
                  onClick={() => setPage((p) => Math.max(0, p - 1))}
                  disabled={!hasPrevPage || loading}
                  className="inline-flex items-center gap-1 rounded-lg border border-slate-200 bg-white px-2.5 py-1 text-xs font-medium text-slate-700 hover:bg-slate-50 disabled:opacity-45"
                >
                  <ChevronLeft className="h-3.5 w-3.5" />
                  <span>Trang trước</span>
                </button>
                <button
                  type="button"
                  onClick={() => setPage((p) => p + 1)}
                  disabled={!hasNextPage || loading}
                  className="inline-flex items-center gap-1 rounded-lg border border-slate-200 bg-white px-2.5 py-1 text-xs font-medium text-slate-700 hover:bg-slate-50 disabled:opacity-45"
                >
                  <span>Trang sau</span>
                  <ChevronRight className="h-3.5 w-3.5" />
                </button>
              </div>
            </div>
          </div>

          {/* Inspector / Create Form */}
          <div className="rounded-2xl border border-slate-200 bg-white p-4">
            {!isAddMode && !selectedStop ? (
              <div className="flex flex-col items-center justify-center py-8 text-center text-sm text-slate-500">
                <MapPin className="mb-2 h-6 w-6 text-slate-400" />
                <p>Chọn một trạm trong danh sách hoặc trên bản đồ để chỉnh sửa,</p>
                <p>hoặc bấm &ldquo;Thêm trạm&rdquo; để tạo trạm mới.</p>
              </div>
            ) : (
              <form onSubmit={handleSaveStop} className="space-y-3.5">
                <div className="flex items-center justify-between">
                  <h2 className="text-base font-semibold text-slate-900">
                    {isAddMode ? 'Tạo trạm mới' : `Chỉnh sửa Trạm #${selectedStop?.id}`}
                  </h2>
                  {!isAddMode && selectedStop && (
                    <button
                      type="button"
                      onClick={() => setConfirmDeleteOpen(true)}
                      className="inline-flex items-center gap-1 rounded-lg border border-red-200 px-2.5 py-1 text-xs font-medium text-[#BA1A1A] hover:bg-red-50"
                    >
                      <Trash2 className="h-3.5 w-3.5" />
                      <span>Xoá trạm</span>
                    </button>
                  )}
                </div>

                <div>
                  <label
                    htmlFor="stop-name"
                    className="mb-1 block text-xs font-medium text-slate-700"
                  >
                    Tên trạm *
                  </label>
                  <input
                    id="stop-name"
                    type="text"
                    value={form.name}
                    onChange={(e) => setForm((prev) => ({ ...prev, name: e.target.value }))}
                    placeholder="VD: Bến Thành"
                    className="w-full rounded-xl border border-slate-300 px-3 py-2 text-sm outline-none focus:border-[#006B46] focus:ring-2 focus:ring-[#006B46]/20"
                  />
                </div>

                <div>
                  <label
                    htmlFor="stop-address"
                    className="mb-1 block text-xs font-medium text-slate-700"
                  >
                    Địa chỉ
                  </label>
                  <input
                    id="stop-address"
                    type="text"
                    value={form.address}
                    onChange={(e) => setForm((prev) => ({ ...prev, address: e.target.value }))}
                    placeholder="VD: Đường Lê Lợi, Quận 1"
                    className="w-full rounded-xl border border-slate-300 px-3 py-2 text-sm outline-none focus:border-[#006B46] focus:ring-2 focus:ring-[#006B46]/20"
                  />
                </div>

                <div className="grid grid-cols-2 gap-3">
                  <div>
                    <label
                      htmlFor="stop-lat"
                      className="mb-1 block text-xs font-medium text-slate-700"
                    >
                      Vĩ độ (lat)
                    </label>
                    <input
                      id="stop-lat"
                      type="number"
                      step="any"
                      value={form.lat}
                      onChange={(e) => setForm((prev) => ({ ...prev, lat: e.target.value }))}
                      className="w-full rounded-xl border border-slate-300 px-3 py-2 text-sm outline-none focus:border-[#006B46]"
                    />
                  </div>
                  <div>
                    <label
                      htmlFor="stop-lng"
                      className="mb-1 block text-xs font-medium text-slate-700"
                    >
                      Kinh độ (lng)
                    </label>
                    <input
                      id="stop-lng"
                      type="number"
                      step="any"
                      value={form.lng}
                      onChange={(e) => setForm((prev) => ({ ...prev, lng: e.target.value }))}
                      className="w-full rounded-xl border border-slate-300 px-3 py-2 text-sm outline-none focus:border-[#006B46]"
                    />
                  </div>
                </div>

                <p className="text-xs text-slate-500">
                  Mẹo: Bạn có thể kéo thả marker trực tiếp trên bản đồ để cập nhật toạ độ.
                </p>

                <button
                  type="submit"
                  disabled={saving}
                  className="inline-flex w-full items-center justify-center gap-2 rounded-xl bg-[#006B46] px-4 py-2 text-sm font-semibold text-white hover:bg-[#005738] disabled:opacity-60"
                >
                  <Save className="h-4 w-4" />
                  <span>
                    {saving
                      ? 'Đang lưu...'
                      : isAddMode
                        ? 'Tạo trạm mới'
                        : 'Lưu thay đổi'}
                  </span>
                </button>

                {/* Serving routes section */}
                {!isAddMode && selectedStop && (
                  <div className="border-t border-slate-100 pt-3">
                    <div className="mb-2 text-xs font-semibold uppercase tracking-wide text-slate-500">
                      Các tuyến đi qua trạm này
                    </div>
                    {loadingDetail ? (
                      <div className="text-xs text-slate-500">Đang tải danh sách tuyến...</div>
                    ) : !selectedStop.routeRefs || selectedStop.routeRefs.length === 0 ? (
                      <div className="text-xs text-slate-500">
                        Trạm chưa được gắn vào chiều tuyến nào.
                      </div>
                    ) : (
                      <div className="flex flex-wrap gap-1.5">
                        {selectedStop.routeRefs.map((ref) => (
                          <Link
                            key={`${ref.routeId}-${ref.direction}`}
                            to={`/directions?routeId=${ref.routeId}&direction=${ref.direction}`}
                            className="inline-flex items-center gap-1 rounded-full border border-emerald-200 bg-emerald-50 px-2.5 py-1 text-xs font-medium text-[#006B46] hover:bg-emerald-100"
                          >
                            <span>Tuyến {ref.routeNo}</span>
                            <span className="text-emerald-700/75">
                              · {directionLabel(ref.direction)}
                            </span>
                          </Link>
                        ))}
                      </div>
                    )}
                  </div>
                )}
              </form>
            )}
          </div>
        </div>

        {/* Right column: Interactive Leaflet OSM Map */}
        <div className="lg:col-span-7">
          <StopsMap
            stops={stops}
            selectedStopId={isAddMode ? null : (selectedStop?.id ?? null)}
            draftPosition={activeDraftPosition}
            isAddMode={isAddMode}
            onSelectStop={(stop) => void handleSelectStop(stop)}
            onMapClick={handleMapClick}
            onDragPositionChange={handleDragPositionChange}
          />
        </div>
      </div>

      {/* Confirm delete dialog */}
      <ConfirmDialog
        open={confirmDeleteOpen}
        title={selectedStop ? `Xoá trạm "${selectedStop.name}"?` : ''}
        description="Nếu trạm đang được sử dụng bởi bất kỳ Lượt trạm nào, hệ thống sẽ chặn thao tác xoá để bảo vệ tính toàn vẹn lộ trình."
        confirmLabel="Xoá trạm"
        variant="danger"
        busy={deleting}
        onConfirm={() => void handleConfirmDelete()}
        onClose={() => setConfirmDeleteOpen(false)}
      />

      {/* 409 STOP_IN_USE conflict dialog */}
      <ConfirmDialog
        open={conflictRoutes !== null}
        title="Không thể xoá trạm đang được sử dụng"
        hideConfirm
        cancelLabel="Đã hiểu"
        onClose={() => {
          setConflictRoutes(null);
          setConflictMessage(null);
        }}
      >
        <div className="flex items-start gap-2.5 rounded-xl border border-amber-200 bg-amber-50 p-3 text-amber-900">
          <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0 text-amber-600" />
          <p>{conflictMessage ?? 'Trạm này đang xuất hiện trong các chiều tuyến sau:'}</p>
        </div>

        {conflictRoutes && conflictRoutes.length > 0 && (
          <div className="space-y-2">
            <p className="text-xs font-semibold uppercase tracking-wide text-slate-500">
              Danh sách tuyến tham chiếu ({conflictRoutes.length}):
            </p>
            <ul className="max-h-48 space-y-1.5 overflow-y-auto">
              {conflictRoutes.map((ref) => (
                <li
                  key={`${ref.routeId}-${ref.direction}`}
                  className="flex items-center justify-between rounded-xl border border-slate-200 px-3 py-2 text-sm"
                >
                  <span className="font-medium text-slate-800">
                    Tuyến {ref.routeNo} — {directionLabel(ref.direction)}
                  </span>
                  <Link
                    to={`/directions?routeId=${ref.routeId}&direction=${ref.direction}`}
                    className="text-xs font-semibold text-[#006B46] hover:underline"
                  >
                    Mở lộ trình
                  </Link>
                </li>
              ))}
            </ul>
          </div>
        )}
      </ConfirmDialog>
    </div>
  );
}
