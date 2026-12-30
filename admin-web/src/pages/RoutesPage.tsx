import { useCallback, useEffect, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  AlertCircle,
  Archive,
  Pencil,
  Plus,
  Route as RouteIcon,
  Search,
  Trash2,
} from 'lucide-react';
import { isApiError } from '../api/client';
import type {
  AdminRouteDto,
  RouteCategoryFilter,
  RouteInputDto,
  RouteStatus,
} from '../api/types';
import { ConfirmDialog } from '../components/ConfirmDialog';
import { RouteFormModal } from '../components/RouteFormModal';
import { StatusBadge } from '../components/StatusBadge';
import { useApiClient } from '../context/ApiContext';
import { formatVnd, minutesToHHmm } from '../utils/formatters';

export function RoutesPage() {
  const api = useApiClient();
  const [routes, setRoutes] = useState<AdminRouteDto[]>([]);
  const [total, setTotal] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const [searchQuery, setSearchQuery] = useState('');
  const [statusFilter, setStatusFilter] = useState<RouteStatus | ''>('');
  const [categoryFilter, setCategoryFilter] = useState<RouteCategoryFilter>('');

  const [modalOpen, setModalOpen] = useState(false);
  const [editingRoute, setEditingRoute] = useState<AdminRouteDto | null>(null);
  const [modalSubmitting, setModalSubmitting] = useState(false);
  const [modalError, setModalError] = useState<string | null>(null);

  const [deleteTarget, setDeleteTarget] = useState<AdminRouteDto | null>(null);
  const [deleting, setDeleting] = useState(false);
  const [actionNotice, setActionNotice] = useState<string | null>(null);

  const requestIdRef = useRef(0);

  const fetchRoutes = useCallback(async () => {
    const reqId = ++requestIdRef.current;
    setLoading(true);
    setError(null);
    try {
      const result = await api.listRoutes({
        q: searchQuery.trim() || undefined,
        status: statusFilter || undefined,
        category: categoryFilter || undefined,
      });
      if (reqId !== requestIdRef.current) return;
      setRoutes(result.items);
      setTotal(result.total);
    } catch (err) {
      if (reqId !== requestIdRef.current) return;
      setError(isApiError(err) ? err.message : 'Không thể tải danh sách tuyến.');
    } finally {
      if (reqId === requestIdRef.current) {
        setLoading(false);
      }
    }
  }, [api, searchQuery, statusFilter, categoryFilter]);

  useEffect(() => {
    void fetchRoutes();
  }, [fetchRoutes]);

  const handleOpenCreate = () => {
    setEditingRoute(null);
    setModalError(null);
    setModalOpen(true);
  };

  const handleOpenEdit = (route: AdminRouteDto) => {
    setEditingRoute(route);
    setModalError(null);
    setModalOpen(true);
  };

  const handleSubmitModal = async (input: RouteInputDto) => {
    setModalSubmitting(true);
    setModalError(null);
    try {
      if (editingRoute) {
        const updated = await api.updateRoute(editingRoute.id, input);
        setActionNotice(`Đã cập nhật Tuyến ${updated.routeNo}.`);
      } else {
        const created = await api.createRoute(input);
        setActionNotice(`Đã tạo mới Tuyến ${created.routeNo} (${created.status}).`);
      }
      setModalOpen(false);
      setEditingRoute(null);
      await fetchRoutes();
    } catch (err) {
      setModalError(isApiError(err) ? err.message : 'Không thể lưu thông tin tuyến.');
    } finally {
      setModalSubmitting(false);
    }
  };

  const handleArchiveRoute = async (route: AdminRouteDto) => {
    setError(null);
    try {
      await api.updateRoute(route.id, {
        routeNo: route.routeNo,
        name: route.name,
        type: route.type,
        operator: route.operator,
        fareVnd: route.fareVnd,
        headwayMin: route.headwayMin,
        headwayMax: route.headwayMax,
        startMinutes: route.startMinutes,
        endMinutes: route.endMinutes,
        timeOfTrip: route.timeOfTrip,
        totalTrip: route.totalTrip,
        timetableIn: route.timetableIn,
        timetableOut: route.timetableOut,
        status: 'ARCHIVED',
      });
      setActionNotice(`Đã chuyển Tuyến ${route.routeNo} sang trạng thái Lưu trữ.`);
      await fetchRoutes();
    } catch (err) {
      setError(isApiError(err) ? err.message : 'Không thể lưu trữ tuyến.');
    }
  };

  const handleConfirmDelete = async () => {
    if (!deleteTarget) return;
    setDeleting(true);
    setError(null);
    try {
      await api.deleteRoute(deleteTarget.id);
      setActionNotice(`Đã xoá Tuyến ${deleteTarget.routeNo}.`);
      setDeleteTarget(null);
      await fetchRoutes();
    } catch (err) {
      setError(isApiError(err) ? err.message : 'Không thể xoá tuyến.');
    } finally {
      setDeleting(false);
    }
  };

  return (
    <div className="mx-auto max-w-7xl space-y-5">
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-slate-900">
            Tuyến xe buýt
          </h1>
          <p className="text-sm text-slate-500">
            Quản lý thông tin vận hành, giá vé, giãn cách và trạng thái phát hành ({total} tuyến).
          </p>
        </div>

        <button
          type="button"
          onClick={handleOpenCreate}
          className="inline-flex items-center justify-center gap-2 rounded-xl bg-[#006B46] px-4 py-2.5 text-sm font-semibold text-white transition-colors hover:bg-[#005738]"
        >
          <Plus className="h-4 w-4" />
          <span>Tạo tuyến mới</span>
        </button>
      </div>

      {/* Filters */}
      <div className="flex flex-col gap-3 rounded-2xl border border-slate-200 bg-white p-4 sm:flex-row sm:items-center">
        <div className="relative flex-1">
          <Search className="pointer-events-none absolute left-3.5 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" />
          <input
            type="search"
            aria-label="Tìm kiếm tuyến"
            value={searchQuery}
            onChange={(e) => setSearchQuery(e.target.value)}
            placeholder="Tìm theo số hiệu hoặc tên tuyến..."
            className="w-full rounded-xl border border-slate-300 bg-white py-2 pl-10 pr-3 text-sm outline-none focus:border-[#006B46] focus:ring-2 focus:ring-[#006B46]/20"
          />
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <select
            aria-label="Lọc theo trạng thái"
            value={statusFilter}
            onChange={(e) => setStatusFilter(e.target.value as RouteStatus | '')}
            className="rounded-xl border border-slate-300 bg-white px-3 py-2 text-sm text-slate-700 outline-none focus:border-[#006B46]"
          >
            <option value="">Tất cả trạng thái</option>
            <option value="PUBLISHED">Đang phát hành (PUBLISHED)</option>
            <option value="DRAFT">Bản nháp (DRAFT)</option>
            <option value="ARCHIVED">Lưu trữ (ARCHIVED)</option>
          </select>

          <select
            aria-label="Lọc theo nhóm tuyến"
            value={categoryFilter}
            onChange={(e) => setCategoryFilter(e.target.value as RouteCategoryFilter)}
            className="rounded-xl border border-slate-300 bg-white px-3 py-2 text-sm text-slate-700 outline-none focus:border-[#006B46]"
          >
            <option value="">Tất cả nhóm</option>
            <option value="subsidized">Trợ giá</option>
            <option value="vinbus">VinBus</option>
          </select>
        </div>
      </div>

      {actionNotice && (
        <div
          role="status"
          className="flex items-center justify-between rounded-xl border border-emerald-200 bg-emerald-50 px-4 py-3 text-sm text-[#005738]"
        >
          <span>{actionNotice}</span>
          <button
            type="button"
            onClick={() => setActionNotice(null)}
            className="text-xs font-medium underline hover:no-underline"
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

      {/* Table */}
      <div className="overflow-hidden rounded-2xl border border-slate-200 bg-white">
        <div className="overflow-x-auto">
          <table className="min-w-full divide-y divide-slate-200 text-left text-sm">
            <thead className="bg-slate-50 text-xs font-semibold uppercase tracking-wide text-slate-500">
              <tr>
                <th className="px-4 py-3">Tuyến</th>
                <th className="px-4 py-3">Loại hình & Đơn vị</th>
                <th className="px-4 py-3">Vận hành</th>
                <th className="px-4 py-3">Chiều tuyến</th>
                <th className="px-4 py-3">Trạng thái</th>
                <th className="px-4 py-3 text-right">Thao tác</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {loading ? (
                <tr>
                  <td colSpan={6} className="px-4 py-10 text-center text-slate-500">
                    Đang tải danh sách tuyến...
                  </td>
                </tr>
              ) : routes.length === 0 ? (
                <tr>
                  <td colSpan={6} className="px-4 py-10 text-center text-slate-500">
                    Không tìm thấy tuyến nào khớp bộ lọc hiện tại.
                  </td>
                </tr>
              ) : (
                routes.map((route) => {
                  const dir0 = route.directions?.find((d) => d.direction === 0);
                  const dir1 = route.directions?.find((d) => d.direction === 1);
                  return (
                    <tr key={route.id} className="hover:bg-[#F4FAF6]/60">
                      <td className="px-4 py-3.5 align-top">
                        <div className="flex items-start gap-2.5">
                          <span className="inline-flex min-w-11 items-center justify-center rounded-lg bg-[#006B46] px-2 py-1 text-xs font-bold text-white">
                            {route.routeNo}
                          </span>
                          <div>
                            <div className="font-semibold text-slate-900">{route.name}</div>
                            <div className="mt-0.5 text-xs text-slate-500">
                              ID #{route.id} · {route.totalTrip} chuyến/ngày · {route.timeOfTrip} phút
                            </div>
                          </div>
                        </div>
                      </td>

                      <td className="px-4 py-3.5 align-top">
                        <div className="font-medium text-slate-800">{route.type}</div>
                        <div className="mt-0.5 text-xs text-slate-500">{route.operator}</div>
                      </td>

                      <td className="px-4 py-3.5 align-top whitespace-nowrap">
                        <div className="font-semibold text-[#006B46]">
                          {formatVnd(route.fareVnd)}
                        </div>
                        <div className="mt-0.5 text-xs text-slate-600">
                          Giãn cách: {route.headwayMin}–{route.headwayMax} phút
                        </div>
                        <div className="text-xs text-slate-500">
                          {minutesToHHmm(route.startMinutes)} – {minutesToHHmm(route.endMinutes)}
                        </div>
                      </td>

                      <td className="px-4 py-3.5 align-top text-xs text-slate-600">
                        <div>Chiều đi: {dir0 ? `${dir0.stopCount} trạm` : '—'}</div>
                        <div>Chiều về: {dir1 ? `${dir1.stopCount} trạm` : '—'}</div>
                      </td>

                      <td className="px-4 py-3.5 align-top whitespace-nowrap">
                        <StatusBadge status={route.status} />
                      </td>

                      <td className="px-4 py-3.5 align-top">
                        <div className="flex items-center justify-end gap-1.5">
                          <Link
                            to={`/directions?routeId=${route.id}&direction=0`}
                            className="inline-flex items-center gap-1 rounded-lg border border-emerald-200 bg-emerald-50 px-2.5 py-1.5 text-xs font-medium text-[#006B46] hover:bg-emerald-100"
                          >
                            <RouteIcon className="h-3.5 w-3.5" />
                            <span>Chiều & Lộ trình</span>
                          </Link>
                          <button
                            type="button"
                            onClick={() => handleOpenEdit(route)}
                            aria-label={`Sửa tuyến ${route.routeNo}`}
                            className="inline-flex items-center gap-1 rounded-lg border border-slate-200 bg-white px-2.5 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50"
                          >
                            <Pencil className="h-3.5 w-3.5" />
                            <span>Sửa</span>
                          </button>
                          {route.status !== 'ARCHIVED' && (
                            <button
                              type="button"
                              onClick={() => void handleArchiveRoute(route)}
                              aria-label={`Lưu trữ tuyến ${route.routeNo}`}
                              className="inline-flex items-center gap-1 rounded-lg border border-amber-200 bg-amber-50 px-2.5 py-1.5 text-xs font-medium text-amber-800 hover:bg-amber-100"
                            >
                              <Archive className="h-3.5 w-3.5" />
                              <span>Lưu trữ</span>
                            </button>
                          )}
                          <button
                            type="button"
                            onClick={() => setDeleteTarget(route)}
                            aria-label={`Xoá tuyến ${route.routeNo}`}
                            className="inline-flex items-center gap-1 rounded-lg border border-red-200 bg-white px-2.5 py-1.5 text-xs font-medium text-[#BA1A1A] hover:bg-red-50"
                          >
                            <Trash2 className="h-3.5 w-3.5" />
                            <span>Xoá</span>
                          </button>
                        </div>
                      </td>
                    </tr>
                  );
                })
              )}
            </tbody>
          </table>
        </div>
      </div>

      <RouteFormModal
        open={modalOpen}
        initialRoute={editingRoute}
        submitting={modalSubmitting}
        errorMessage={modalError}
        onSubmit={handleSubmitModal}
        onClose={() => {
          setModalOpen(false);
          setEditingRoute(null);
        }}
      />

      <ConfirmDialog
        open={deleteTarget !== null}
        title={deleteTarget ? `Xoá Tuyến ${deleteTarget.routeNo}?` : ''}
        description={
          deleteTarget
            ? `Thao tác này sẽ xoá tuyến "${deleteTarget.name}" cùng toàn bộ Chiều tuyến và Lượt trạm liên quan khỏi cơ sở dữ liệu.`
            : undefined
        }
        confirmLabel="Xoá tuyến"
        variant="danger"
        busy={deleting}
        onConfirm={() => void handleConfirmDelete()}
        onClose={() => setDeleteTarget(null)}
      />
    </div>
  );
}
