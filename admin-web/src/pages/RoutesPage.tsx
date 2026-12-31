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
      setError(isApiError(err) ? err.message : 'Không tải được danh sách tuyến.');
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
        setActionNotice(`Đã cập nhật tuyến ${updated.routeNo}.`);
      } else {
        const created = await api.createRoute(input);
        setActionNotice(`Đã tạo tuyến ${created.routeNo}.`);
      }
      setModalOpen(false);
      setEditingRoute(null);
      await fetchRoutes();
    } catch (err) {
      setModalError(isApiError(err) ? err.message : 'Không lưu được tuyến.');
    } finally {
      setModalSubmitting(false);
    }
  };

  const handleArchiveRoute = async (route: AdminRouteDto) => {
    setError(null);
    try {
      await api.updateRoute(route.id, { status: 'ARCHIVED' });
      setActionNotice(`Đã lưu trữ tuyến ${route.routeNo}.`);
      await fetchRoutes();
    } catch (err) {
      setError(isApiError(err) ? err.message : 'Không lưu trữ được tuyến.');
    }
  };

  const handleConfirmDelete = async () => {
    if (!deleteTarget) return;
    setDeleting(true);
    setError(null);
    try {
      await api.deleteRoute(deleteTarget.id);
      setActionNotice(`Đã xoá tuyến ${deleteTarget.routeNo}.`);
      setDeleteTarget(null);
      await fetchRoutes();
    } catch (err) {
      setError(isApiError(err) ? err.message : 'Không xoá được tuyến.');
    } finally {
      setDeleting(false);
    }
  };

  return (
    <div className="mx-auto max-w-7xl space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="flex items-center gap-2.5">
          <h1 className="text-2xl font-bold tracking-tight text-[#161D17]">Tuyến xe buýt</h1>
          <span className="rounded-full bg-[#BBEFC4] px-2.5 py-0.5 text-xs font-semibold text-[#1A4627]">
            {total} tuyến
          </span>
        </div>

        <button
          type="button"
          onClick={handleOpenCreate}
          className="inline-flex items-center justify-center gap-2 rounded-full bg-[#0CA656] px-4 py-2 text-sm font-semibold text-white transition-colors hover:bg-[#0A8F49]"
        >
          <Plus className="h-4 w-4" />
          <span>Tạo tuyến mới</span>
        </button>
      </div>

      {/* Filters */}
      <div className="flex flex-col gap-2.5 rounded-2xl border border-[#BCCABC]/70 bg-white p-3.5 sm:flex-row sm:items-center">
        <div className="relative flex-1">
          <Search className="pointer-events-none absolute left-3.5 top-1/2 h-4 w-4 -translate-y-1/2 text-[#6D7B6E]" />
          <input
            type="search"
            aria-label="Tìm kiếm tuyến"
            value={searchQuery}
            onChange={(e) => setSearchQuery(e.target.value)}
            placeholder="Tìm tuyến..."
            className="w-full rounded-full border border-[#BCCABC] bg-[#EEF6EB]/45 py-2 pl-10 pr-4 text-sm text-[#161D17] outline-none transition focus:border-[#0CA656] focus:bg-white focus:ring-2 focus:ring-[#0CA656]/20"
          />
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <select
            aria-label="Lọc theo trạng thái"
            value={statusFilter}
            onChange={(e) => setStatusFilter(e.target.value as RouteStatus | '')}
            className="rounded-full border border-[#BCCABC] bg-white px-3.5 py-2 text-sm text-[#3D4A3F] outline-none focus:border-[#0CA656]"
          >
            <option value="">Trạng thái</option>
            <option value="PUBLISHED">Đang phát hành</option>
            <option value="DRAFT">Bản nháp</option>
            <option value="ARCHIVED">Lưu trữ</option>
          </select>

          <select
            aria-label="Lọc theo nhóm tuyến"
            value={categoryFilter}
            onChange={(e) => setCategoryFilter(e.target.value as RouteCategoryFilter)}
            className="rounded-full border border-[#BCCABC] bg-white px-3.5 py-2 text-sm text-[#3D4A3F] outline-none focus:border-[#0CA656]"
          >
            <option value="">Nhóm</option>
            <option value="subsidized">Trợ giá</option>
            <option value="vinbus">VinBus</option>
          </select>
        </div>
      </div>

      {actionNotice && (
        <div
          role="status"
          className="flex items-center justify-between rounded-2xl border border-[#0CA656]/25 bg-[#BBEFC4]/45 px-4 py-2.5 text-sm text-[#1A4627]"
        >
          <span>{actionNotice}</span>
          <button
            type="button"
            onClick={() => setActionNotice(null)}
            className="text-xs font-semibold underline hover:no-underline"
          >
            Ẩn
          </button>
        </div>
      )}

      {error && (
        <div
          role="alert"
          className="flex items-start gap-2 rounded-2xl border border-red-200 bg-red-50 px-4 py-2.5 text-sm text-[#BA1A1A]"
        >
          <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" />
          <span>{error}</span>
        </div>
      )}

      {/* Table */}
      <div className="overflow-hidden rounded-2xl border border-[#BCCABC]/70 bg-white">
        <div className="overflow-x-auto">
          <table className="min-w-full divide-y divide-[#E3EAE0] text-left text-sm">
            <thead className="bg-[#EEF6EB]/75 text-xs font-semibold uppercase tracking-wide text-[#3D4A3F]">
              <tr>
                <th className="px-4 py-3">Tuyến</th>
                <th className="px-4 py-3">Đơn vị</th>
                <th className="px-4 py-3">Giá vé &amp; Giờ</th>
                <th className="px-4 py-3">Trạm</th>
                <th className="px-4 py-3">Trạng thái</th>
                <th className="px-4 py-3 text-right">Thao tác</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-[#E3EAE0]/70">
              {loading ? (
                <tr>
                  <td colSpan={6} className="px-4 py-10 text-center text-[#3D4A3F]">
                    Đang tải...
                  </td>
                </tr>
              ) : routes.length === 0 ? (
                <tr>
                  <td colSpan={6} className="px-4 py-10 text-center text-[#3D4A3F]">
                    Không có tuyến phù hợp.
                  </td>
                </tr>
              ) : (
                routes.map((route) => {
                  const dir0 = route.directions?.find((d) => d.direction === 0);
                  const dir1 = route.directions?.find((d) => d.direction === 1);
                  return (
                    <tr key={route.id} className="hover:bg-[#F4FCF1]">
                      <td className="px-4 py-3 align-top">
                        <div className="flex items-start gap-2.5">
                          <span className="inline-flex min-w-11 items-center justify-center rounded-full bg-[#0CA656] px-2.5 py-0.5 text-xs font-bold text-white">
                            {route.routeNo}
                          </span>
                          <div className="min-w-0">
                            <div className="font-semibold text-[#161D17]">{route.name}</div>
                            <div className="mt-0.5 text-xs text-[#3D4A3F]/80">
                              #{route.id} · {route.timeOfTrip} phút
                            </div>
                          </div>
                        </div>
                      </td>

                      <td className="px-4 py-3 align-top">
                        <div className="font-medium text-[#161D17]">{route.type}</div>
                        <div className="mt-0.5 text-xs text-[#3D4A3F]/80">{route.operator}</div>
                      </td>

                      <td className="px-4 py-3 align-top whitespace-nowrap">
                        <span className="inline-flex rounded-full border border-[#BCCABC] bg-[#EEF6EB] px-2.5 py-0.5 text-xs font-semibold text-[#161D17]">
                          {formatVnd(route.fareVnd)}
                        </span>
                        <div className="mt-1 text-xs text-[#3D4A3F]">
                          {minutesToHHmm(route.startMinutes)}–{minutesToHHmm(route.endMinutes)} ·{' '}
                          {route.headwayMin}–{route.headwayMax}p
                        </div>
                      </td>

                      <td className="px-4 py-3 align-top whitespace-nowrap text-xs text-[#3D4A3F]">
                        <div className="flex items-center gap-1.5">
                          <span className="h-2 w-2 rounded-full bg-[#1E88E5]" />
                          <span>{dir0 ? `${dir0.stopCount}` : '—'}</span>
                        </div>
                        <div className="mt-0.5 flex items-center gap-1.5">
                          <span className="h-2 w-2 rounded-full bg-[#F59E0B]" />
                          <span>{dir1 ? `${dir1.stopCount}` : '—'}</span>
                        </div>
                      </td>

                      <td className="px-4 py-3 align-top whitespace-nowrap">
                        <StatusBadge status={route.status} />
                      </td>

                      <td className="px-4 py-3 align-top">
                        <div className="flex items-center justify-end gap-1.5">
                          <Link
                            to={`/directions?routeId=${route.id}&direction=0`}
                            className="inline-flex items-center gap-1 rounded-full bg-[#EEF6EB] px-3 py-1.5 text-xs font-semibold text-[#0CA656] transition-colors hover:bg-[#BBEFC4]/70"
                          >
                            <RouteIcon className="h-3.5 w-3.5" />
                            <span>Lộ trình</span>
                          </Link>
                          <button
                            type="button"
                            onClick={() => handleOpenEdit(route)}
                            aria-label={`Sửa tuyến ${route.routeNo}`}
                            title="Sửa"
                            className="inline-flex h-8 w-8 items-center justify-center rounded-full border border-[#BCCABC] bg-white text-[#3D4A3F] transition-colors hover:bg-[#EEF6EB]"
                          >
                            <Pencil className="h-3.5 w-3.5" />
                          </button>
                          {route.status !== 'ARCHIVED' && (
                            <button
                              type="button"
                              onClick={() => void handleArchiveRoute(route)}
                              aria-label={`Lưu trữ tuyến ${route.routeNo}`}
                              title="Lưu trữ"
                              className="inline-flex h-8 w-8 items-center justify-center rounded-full border border-amber-200 bg-amber-50 text-amber-800 transition-colors hover:bg-amber-100"
                            >
                              <Archive className="h-3.5 w-3.5" />
                            </button>
                          )}
                          <button
                            type="button"
                            onClick={() => setDeleteTarget(route)}
                            aria-label={`Xoá tuyến ${route.routeNo}`}
                            title="Xoá"
                            className="inline-flex h-8 w-8 items-center justify-center rounded-full border border-red-200 bg-white text-[#BA1A1A] transition-colors hover:bg-red-50"
                          >
                            <Trash2 className="h-3.5 w-3.5" />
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
        title={deleteTarget ? `Xoá tuyến ${deleteTarget.routeNo}?` : ''}
        description={
          deleteTarget ? `Xoá "${deleteTarget.name}" cùng toàn bộ lộ trình liên quan.` : undefined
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
