import { useCallback, useEffect, useRef, useState, type FormEvent } from 'react';
import { Plus, X } from 'lucide-react';
import { getApiErrorMessage, isApiError } from '../api/client';
import type { AdminStopDto, LatLng, StopRouteRefDto } from '../api/types';
import { ConfirmDialog } from '../components/ConfirmDialog';
import { StopsMap } from '../components/StopsMap';
import { StopConflictModal } from '../components/stops/StopConflictModal';
import { StopInspectorPanel } from '../components/stops/StopInspectorPanel';
import { StopsListPanel } from '../components/stops/StopsListPanel';
import { StatusBanner } from '../components/ui/StatusBanner';
import { useApiClient } from '../context/ApiContext';
import {
  EMPTY_STOP_FORM,
  parseStopCoordinates,
  stopToForm,
  validateStopForm,
  type StopFormState,
} from '../utils/stopForm';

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
  const [form, setForm] = useState<StopFormState>(EMPTY_STOP_FORM);
  const [saving, setSaving] = useState(false);

  const [confirmDeleteOpen, setConfirmDeleteOpen] = useState(false);
  const [deleting, setDeleting] = useState(false);
  const [conflict, setConflict] = useState<{
    message: string;
    routes: StopRouteRefDto[];
  } | null>(null);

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
      setError(getApiErrorMessage(err, 'Không tải được danh sách trạm.'));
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
      setForm(stopToForm(stop));
      setError(null);
      setLoadingDetail(true);
      try {
        const detail = await api.getStop(stop.id);
        if (reqId !== detailRequestIdRef.current) return;
        setSelectedStop(detail);
        setForm(stopToForm(detail));
      } catch (err) {
        if (reqId !== detailRequestIdRef.current) return;
        setError(getApiErrorMessage(err, 'Không tải được chi tiết trạm.'));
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
    setForm(EMPTY_STOP_FORM);
    setError(null);
    setNotice(null);
  };

  const handlePositionChange = useCallback((position: LatLng) => {
    setForm((prev) => ({
      ...prev,
      lat: String(position.lat),
      lng: String(position.lng),
    }));
  }, []);

  const handleFieldChange = <K extends keyof StopFormState>(
    field: K,
    value: StopFormState[K],
  ) => {
    setForm((prev) => ({ ...prev, [field]: value }));
  };

  const handleSaveStop = async (event: FormEvent) => {
    event.preventDefault();
    setError(null);
    setNotice(null);

    const validated = validateStopForm(form);
    if (!validated.ok) {
      setError(validated.error);
      return;
    }

    setSaving(true);
    try {
      if (isAddMode || !selectedStop) {
        const created = await api.createStop(validated.data);
        setIsAddMode(false);
        setSelectedStop(created);
        setForm(stopToForm(created));
        setNotice(`Đã tạo "${created.name}" (#${created.id}).`);
      } else {
        const updated = await api.updateStop(selectedStop.id, validated.data);
        setSelectedStop((prev) => ({
          ...updated,
          routeRefs: updated.routeRefs ?? prev?.routeRefs,
        }));
        setNotice(`Đã lưu "${updated.name}" (#${updated.id}).`);
      }
      await fetchStops();
    } catch (err) {
      setError(getApiErrorMessage(err, 'Không lưu được trạm.'));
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
        setConflict({
          message: err.message,
          routes: err.referencingRoutes ?? [],
        });
      } else {
        setError(getApiErrorMessage(err, 'Không xoá được trạm.'));
      }
    } finally {
      setDeleting(false);
    }
  };

  const activeDraftPosition =
    isAddMode || selectedStop !== null ? parseStopCoordinates(form.lat, form.lng) : null;

  return (
    <div className="flex flex-col gap-3 lg:h-[calc(100vh-2rem)]">
      <div className="flex shrink-0 flex-wrap items-center justify-between gap-2">
        <div className="flex items-center gap-2.5">
          <h1 className="text-xl font-bold tracking-tight text-ink">Trạm dừng</h1>
          <span className="rounded-full bg-brand-soft px-2.5 py-0.5 text-xs font-semibold text-brand-ink">
            {total.toLocaleString('vi-VN')} trạm
          </span>
        </div>

        <button
          type="button"
          onClick={isAddMode ? () => setIsAddMode(false) : handleStartAddMode}
          className={`inline-flex items-center justify-center gap-1.5 rounded-full px-4 py-2 text-sm font-semibold transition-colors ${
            isAddMode
              ? 'border border-amber-300 bg-amber-50 text-amber-900 hover:bg-amber-100'
              : 'bg-brand text-white hover:bg-brand-hover'
          }`}
        >
          {isAddMode ? <X className="h-4 w-4" /> : <Plus className="h-4 w-4" />}
          <span>{isAddMode ? 'Huỷ thêm' : 'Thêm trạm'}</span>
        </button>
      </div>

      {notice && (
        <StatusBanner
          variant="success"
          message={notice}
          onDismiss={() => setNotice(null)}
          className="shrink-0 py-2"
        />
      )}

      {error && (
        <StatusBanner variant="error" message={error} className="shrink-0 py-2" />
      )}

      <div className="grid min-h-0 flex-1 grid-cols-1 gap-3 lg:grid-cols-12">
        <div className="flex min-h-0 flex-col gap-3 lg:col-span-4 xl:col-span-4">
          <StopsListPanel
            stops={stops}
            total={total}
            loading={loading}
            searchQuery={searchQuery}
            page={page}
            pageSize={pageSize}
            selectedStopId={isAddMode ? null : (selectedStop?.id ?? null)}
            onSearchChange={setSearchQuery}
            onSelectStop={(stop) => void handleSelectStop(stop)}
            onPageChange={setPage}
            onPageSizeChange={(nextSize) => {
              setPageSize(nextSize);
              setPage(0);
            }}
          />

          {(isAddMode || selectedStop) && (
            <StopInspectorPanel
              isAddMode={isAddMode}
              selectedStop={selectedStop}
              form={form}
              saving={saving}
              loadingDetail={loadingDetail}
              onFieldChange={handleFieldChange}
              onSubmit={handleSaveStop}
              onRequestDelete={() => setConfirmDeleteOpen(true)}
              onClose={() => {
                setIsAddMode(false);
                setSelectedStop(null);
              }}
            />
          )}
        </div>

        <div className="min-h-[440px] lg:col-span-8 xl:col-span-8">
          <StopsMap
            stops={stops}
            selectedStopId={isAddMode ? null : (selectedStop?.id ?? null)}
            draftPosition={activeDraftPosition}
            isAddMode={isAddMode}
            onSelectStop={(stop) => void handleSelectStop(stop)}
            onPositionChange={handlePositionChange}
          />
        </div>
      </div>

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

      <StopConflictModal
        routes={conflict?.routes ?? null}
        message={conflict?.message ?? null}
        onClose={() => setConflict(null)}
      />
    </div>
  );
}
