import { useCallback, useEffect, useRef, useState, type FormEvent } from 'react';
import { Link } from 'react-router-dom';
import {
  AlertCircle,
  AlertTriangle,
  ChevronLeft,
  ChevronRight,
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
      setError(isApiError(err) ? err.message : 'Không tải được danh sách trạm.');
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
        setError(isApiError(err) ? err.message : 'Không tải được chi tiết trạm.');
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
      setError('Toạ độ không hợp lệ.');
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
        setNotice(`Đã tạo "${created.name}" (#${created.id}).`);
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
        setNotice(`Đã lưu "${updated.name}" (#${updated.id}).`);
      }
      await fetchStops();
    } catch (err) {
      setError(isApiError(err) ? err.message : 'Không lưu được trạm.');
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
      setNotice(`Đã xoá "${selectedStop.name}".`);
      setConfirmDeleteOpen(false);
      setSelectedStop(null);
      await fetchStops();
    } catch (err) {
      setConfirmDeleteOpen(false);
      if (isApiError(err) && err.status === 409 && err.code === 'STOP_IN_USE') {
        setConflictMessage(err.message);
        setConflictRoutes(err.referencingRoutes ?? []);
      } else {
        setError(isApiError(err) ? err.message : 'Không xoá được trạm.');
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
    <div className="flex flex-col gap-3 lg:h-[calc(100vh-2rem)]">
      <div className="flex shrink-0 flex-wrap items-center justify-between gap-2">
        <div className="flex items-center gap-2.5">
          <h1 className="text-xl font-bold tracking-tight text-[#161D17]">Trạm dừng</h1>
          <span className="rounded-full bg-[#BBEFC4] px-2.5 py-0.5 text-xs font-semibold text-[#1A4627]">
            {total.toLocaleString('vi-VN')} trạm
          </span>
        </div>

        <button
          type="button"
          onClick={isAddMode ? handleCancelAddMode : handleStartAddMode}
          className={`inline-flex items-center justify-center gap-1.5 rounded-full px-4 py-2 text-sm font-semibold transition-colors ${
            isAddMode
              ? 'border border-amber-300 bg-amber-50 text-amber-900 hover:bg-amber-100'
              : 'bg-[#0CA656] text-white hover:bg-[#0A8F49]'
          }`}
        >
          {isAddMode ? <X className="h-4 w-4" /> : <Plus className="h-4 w-4" />}
          <span>{isAddMode ? 'Huỷ thêm' : 'Thêm trạm'}</span>
        </button>
      </div>

      {notice && (
        <div
          role="status"
          className="flex shrink-0 items-center justify-between rounded-2xl border border-[#0CA656]/25 bg-[#BBEFC4]/45 px-4 py-2 text-sm text-[#1A4627]"
        >
          <span>{notice}</span>
          <button
            type="button"
            onClick={() => setNotice(null)}
            className="text-xs font-semibold underline"
          >
            Ẩn
          </button>
        </div>
      )}

      {error && (
        <div
          role="alert"
          className="flex shrink-0 items-start gap-2 rounded-2xl border border-red-200 bg-red-50 px-4 py-2 text-sm text-[#BA1A1A]"
        >
          <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" />
          <span>{error}</span>
        </div>
      )}

      <div className="grid min-h-0 flex-1 grid-cols-1 gap-3 lg:grid-cols-12">
        {/* Left column: Full-height Search + List + Collapsible Inspector */}
        <div className="flex min-h-0 flex-col gap-3 lg:col-span-4 xl:col-span-4">
          {/* Search + List */}
          <div className="flex min-h-[220px] flex-1 flex-col overflow-hidden rounded-2xl border border-[#BCCABC]/70 bg-white">
            <div className="shrink-0 border-b border-[#E3EAE0] p-2.5">
              <div className="relative">
                <Search className="pointer-events-none absolute left-3.5 top-1/2 h-4 w-4 -translate-y-1/2 text-[#6D7B6E]" />
                <input
                  type="search"
                  aria-label="Tìm kiếm trạm"
                  value={searchQuery}
                  onChange={(e) => setSearchQuery(e.target.value)}
                  placeholder="Tìm trạm..."
                  className="w-full rounded-full border border-[#BCCABC] bg-[#EEF6EB]/45 py-1.5 pl-10 pr-4 text-sm text-[#161D17] outline-none transition focus:border-[#0CA656] focus:bg-white focus:ring-2 focus:ring-[#0CA656]/20"
                />
              </div>
            </div>

            <div className="min-h-0 flex-1 divide-y divide-[#E3EAE0]/70 overflow-y-auto">
              {loading ? (
                <div className="px-4 py-6 text-center text-sm text-[#3D4A3F]">Đang tải...</div>
              ) : stops.length === 0 ? (
                <div className="px-4 py-6 text-center text-sm text-[#3D4A3F]">
                  Không có trạm phù hợp.
                </div>
              ) : (
                stops.map((stop) => {
                  const isSelected = !isAddMode && selectedStop?.id === stop.id;
                  return (
                    <button
                      key={stop.id}
                      type="button"
                      onClick={() => void handleSelectStop(stop)}
                      className={`flex w-full items-start justify-between gap-2 px-3.5 py-2 text-left transition-colors ${
                        isSelected
                          ? 'bg-[#BBEFC4]/45 text-[#1A4627]'
                          : 'text-[#161D17] hover:bg-[#F4FCF1]'
                      }`}
                    >
                      <div className="min-w-0">
                        <div className="truncate text-sm font-semibold">{stop.name}</div>
                        <div className="truncate text-xs text-[#3D4A3F]/80">
                          {stop.address || '—'}
                        </div>
                      </div>
                      <span className="shrink-0 rounded-full bg-[#EEF6EB] px-2 py-0.5 text-[11px] font-medium text-[#3D4A3F]">
                        #{stop.id}
                      </span>
                    </button>
                  );
                })
              )}
            </div>
            <div className="shrink-0 space-y-2 border-t border-[#E3EAE0] bg-[#EEF6EB]/55 px-3 py-2">
              <div className="flex flex-wrap items-center justify-between gap-2 text-xs text-[#3D4A3F]">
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
                  className="rounded-full border border-[#BCCABC] bg-white px-2.5 py-0.5 text-xs font-medium text-[#3D4A3F] outline-none focus:border-[#0CA656]"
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
                  className="inline-flex items-center gap-1 rounded-full border border-[#BCCABC] bg-white px-3 py-1 text-xs font-medium text-[#3D4A3F] hover:bg-[#F4FCF1] disabled:opacity-45"
                >
                  <ChevronLeft className="h-3.5 w-3.5" />
                  <span>Trang trước</span>
                </button>
                <button
                  type="button"
                  onClick={() => setPage((p) => p + 1)}
                  disabled={!hasNextPage || loading}
                  className="inline-flex items-center gap-1 rounded-full border border-[#BCCABC] bg-white px-3 py-1 text-xs font-medium text-[#3D4A3F] hover:bg-[#F4FCF1] disabled:opacity-45"
                >
                  <span>Trang sau</span>
                  <ChevronRight className="h-3.5 w-3.5" />
                </button>
              </div>
            </div>
          </div>

          {/* Inspector / Create Form (chỉ hiện khi chọn trạm hoặc đang thêm) */}
          {(isAddMode || selectedStop) && (
            <div className="shrink-0 overflow-y-auto rounded-2xl border border-[#BCCABC]/70 bg-white p-3.5">
              <form onSubmit={handleSaveStop} className="space-y-2.5">
                <div className="flex items-center justify-between gap-2">
                  <h2 className="text-sm font-bold text-[#161D17]">
                    {isAddMode ? 'Trạm mới' : `Trạm #${selectedStop?.id}`}
                  </h2>
                  <div className="flex items-center gap-1.5">
                    {!isAddMode && selectedStop && (
                      <button
                        type="button"
                        onClick={() => setConfirmDeleteOpen(true)}
                        className="inline-flex items-center gap-1 rounded-full border border-red-200 px-2.5 py-1 text-xs font-medium text-[#BA1A1A] hover:bg-red-50"
                      >
                        <Trash2 className="h-3.5 w-3.5" />
                        <span>Xoá trạm</span>
                      </button>
                    )}
                    <button
                      type="button"
                      aria-label="Đóng chi tiết trạm"
                      onClick={() => {
                        setIsAddMode(false);
                        setSelectedStop(null);
                      }}
                      className="rounded-full p-1 text-[#6D7B6E] hover:bg-[#EEF6EB]"
                    >
                      <X className="h-4 w-4" />
                    </button>
                  </div>
                </div>

                <div>
                  <label
                    htmlFor="stop-name"
                    className="mb-1 block text-xs font-medium text-[#3D4A3F]"
                  >
                    Tên trạm *
                  </label>
                  <input
                    id="stop-name"
                    type="text"
                    value={form.name}
                    onChange={(e) => setForm((prev) => ({ ...prev, name: e.target.value }))}
                    placeholder="Bến Thành"
                    className="w-full rounded-xl border border-[#BCCABC] px-3 py-1.5 text-sm text-[#161D17] outline-none focus:border-[#0CA656] focus:ring-2 focus:ring-[#0CA656]/20"
                  />
                </div>

                <div>
                  <label
                    htmlFor="stop-address"
                    className="mb-1 block text-xs font-medium text-[#3D4A3F]"
                  >
                    Địa chỉ
                  </label>
                  <input
                    id="stop-address"
                    type="text"
                    value={form.address}
                    onChange={(e) => setForm((prev) => ({ ...prev, address: e.target.value }))}
                    placeholder="Lê Lợi, Quận 1"
                    className="w-full rounded-xl border border-[#BCCABC] px-3 py-1.5 text-sm text-[#161D17] outline-none focus:border-[#0CA656] focus:ring-2 focus:ring-[#0CA656]/20"
                  />
                </div>

                <div className="grid grid-cols-2 gap-2.5">
                  <div>
                    <label
                      htmlFor="stop-lat"
                      className="mb-1 block text-xs font-medium text-[#3D4A3F]"
                    >
                      Vĩ độ (lat)
                    </label>
                    <input
                      id="stop-lat"
                      type="number"
                      step="any"
                      value={form.lat}
                      onChange={(e) => setForm((prev) => ({ ...prev, lat: e.target.value }))}
                      className="w-full rounded-xl border border-[#BCCABC] px-3 py-1.5 text-sm text-[#161D17] outline-none focus:border-[#0CA656]"
                    />
                  </div>
                  <div>
                    <label
                      htmlFor="stop-lng"
                      className="mb-1 block text-xs font-medium text-[#3D4A3F]"
                    >
                      Kinh độ (lng)
                    </label>
                    <input
                      id="stop-lng"
                      type="number"
                      step="any"
                      value={form.lng}
                      onChange={(e) => setForm((prev) => ({ ...prev, lng: e.target.value }))}
                      className="w-full rounded-xl border border-[#BCCABC] px-3 py-1.5 text-sm text-[#161D17] outline-none focus:border-[#0CA656]"
                    />
                  </div>
                </div>

                <button
                  type="submit"
                  disabled={saving}
                  className="inline-flex w-full items-center justify-center gap-2 rounded-full bg-[#0CA656] px-4 py-2 text-sm font-semibold text-white hover:bg-[#0A8F49] disabled:opacity-60"
                >
                  <Save className="h-4 w-4" />
                  <span>
                    {saving ? 'Đang lưu...' : isAddMode ? 'Tạo trạm mới' : 'Lưu thay đổi'}
                  </span>
                </button>

                {!isAddMode && selectedStop && (
                  <div className="border-t border-[#E3EAE0] pt-2.5">
                    <div className="mb-1.5 text-xs font-semibold text-[#3D4A3F]">Tuyến đi qua</div>
                    {loadingDetail ? (
                      <div className="text-xs text-[#3D4A3F]/80">Đang tải...</div>
                    ) : !selectedStop.routeRefs || selectedStop.routeRefs.length === 0 ? (
                      <div className="text-xs text-[#3D4A3F]/80">Chưa có tuyến.</div>
                    ) : (
                      <div className="flex flex-wrap gap-1.5">
                        {selectedStop.routeRefs.map((ref) => (
                          <Link
                            key={`${ref.routeId}-${ref.direction}`}
                            to={`/directions?routeId=${ref.routeId}&direction=${ref.direction}`}
                            className="inline-flex items-center gap-1 rounded-full bg-[#0CA656] px-2.5 py-0.5 text-xs font-semibold text-white hover:bg-[#0A8F49]"
                          >
                            <span>Tuyến {ref.routeNo}</span>
                            <span className="text-white/80">
                              · {directionLabel(ref.direction)}
                            </span>
                          </Link>
                        ))}
                      </div>
                    )}
                  </div>
                )}
              </form>
            </div>
          )}
        </div>

        {/* Right column: Full-height Interactive Leaflet OSM Map */}
        <div className="min-h-[440px] lg:col-span-8 xl:col-span-8">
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
        title={selectedStop ? `Xoá "${selectedStop.name}"?` : ''}
        description="Trạm đang có tuyến đi qua sẽ không thể xoá."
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
        cancelLabel="Đóng"
        onClose={() => {
          setConflictRoutes(null);
          setConflictMessage(null);
        }}
      >
        <div className="flex items-start gap-2 rounded-2xl border border-amber-200 bg-amber-50 p-3 text-amber-900">
          <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0 text-amber-600" />
          <p>{conflictMessage ?? 'Trạm đang thuộc các tuyến sau:'}</p>
        </div>

        {conflictRoutes && conflictRoutes.length > 0 && (
          <ul className="max-h-48 space-y-1.5 overflow-y-auto">
            {conflictRoutes.map((ref) => (
              <li
                key={`${ref.routeId}-${ref.direction}`}
                className="flex items-center justify-between rounded-2xl border border-[#E3EAE0] px-3.5 py-2 text-sm"
              >
                <span className="font-medium text-[#161D17]">
                  Tuyến {ref.routeNo} — {directionLabel(ref.direction)}
                </span>
                <Link
                  to={`/directions?routeId=${ref.routeId}&direction=${ref.direction}`}
                  className="text-xs font-semibold text-[#0CA656] hover:underline"
                >
                  Mở lộ trình
                </Link>
              </li>
            ))}
          </ul>
        )}
      </ConfirmDialog>
    </div>
  );
}
