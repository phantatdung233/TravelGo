import { useCallback, useEffect, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import {
  AlertCircle,
  AlertTriangle,
  ArrowDown,
  ArrowUp,
  Minus,
  Plus,
  Route as RouteIcon,
  Save,
  Search,
  Sparkles,
  Trash2,
  Wand2,
} from 'lucide-react';
import { isApiError } from '../api/client';
import type {
  AdminDirectionDetailDto,
  AdminRouteDto,
  AdminStopDto,
  AdminVisitDto,
  LatLng,
} from '../api/types';
import { DirectionMapEditor } from '../components/DirectionMapEditor';
import { useApiClient } from '../context/ApiContext';
import { formatDistance } from '../utils/formatters';
import {
  buildStraightLine,
  computePolylineMeters,
  insertVertex,
  moveVertex,
  parsePathPoints,
  removeVertex,
  serializePathPoints,
} from '../utils/pathPointsUtils';

function normalizeVisitsOrder(visits: AdminVisitDto[]): AdminVisitDto[] {
  return visits.map((visit, idx) => {
    if (idx === 0) {
      return {
        ...visit,
        stationOrder: 1,
        pathPoints: '',
        lengthMeters: 0,
      };
    }
    const existing = parsePathPoints(visit.pathPoints);
    if (existing.length < 2) {
      const straight = buildStraightLine(
        { lat: visits[idx - 1].lat, lng: visits[idx - 1].lng },
        { lat: visit.lat, lng: visit.lng },
      );
      return {
        ...visit,
        stationOrder: idx + 1,
        pathPoints: serializePathPoints(straight),
        lengthMeters: computePolylineMeters(straight),
      };
    }
    return {
      ...visit,
      stationOrder: idx + 1,
    };
  });
}

export function DirectionEditorPage() {
  const api = useApiClient();
  const [searchParams, setSearchParams] = useSearchParams();

  const [routes, setRoutes] = useState<AdminRouteDto[]>([]);
  const [loadingRoutes, setLoadingRoutes] = useState(true);

  const initialRouteIdParam = Number(searchParams.get('routeId'));
  const initialDirParam = searchParams.get('direction') === '1' ? 1 : 0;

  const [selectedRouteId, setSelectedRouteId] = useState<number | null>(
    Number.isFinite(initialRouteIdParam) && initialRouteIdParam > 0
      ? initialRouteIdParam
      : null,
  );
  const [activeDirection, setActiveDirection] = useState<0 | 1>(initialDirParam);

  const [directionDetail, setDirectionDetail] = useState<AdminDirectionDetailDto | null>(null);
  const [visits, setVisits] = useState<AdminVisitDto[]>([]);
  const [selectedSegmentIndex, setSelectedSegmentIndex] = useState<number | null>(null);
  const [loadingDirection, setLoadingDirection] = useState(false);
  const [isDirty, setIsDirty] = useState(false);
  const [saving, setSaving] = useState(false);
  const [snappingSegment, setSnappingSegment] = useState(false);
  const [snappingAll, setSnappingAll] = useState(false);

  const [stopSearch, setStopSearch] = useState('');
  const [stopResults, setStopResults] = useState<AdminStopDto[]>([]);
  const [searchingStops, setSearchingStops] = useState(false);

  const [newVertexLat, setNewVertexLat] = useState('');
  const [newVertexLng, setNewVertexLng] = useState('');

  const [error, setError] = useState<string | null>(null);
  const [warningToast, setWarningToast] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  // Load route selector options
  useEffect(() => {
    let active = true;
    setLoadingRoutes(true);
    api
      .listRoutes()
      .then((res) => {
        if (!active) return;
        setRoutes(res.items);
        setSelectedRouteId((prev) => {
          if (prev && res.items.some((r) => r.id === prev)) return prev;
          return res.items[0]?.id ?? null;
        });
      })
      .catch((err) => {
        if (!active) return;
        setError(isApiError(err) ? err.message : 'Không thể tải danh sách tuyến.');
      })
      .finally(() => {
        if (active) setLoadingRoutes(false);
      });
    return () => {
      active = false;
    };
  }, [api]);

  const directionId =
    selectedRouteId !== null ? `R${selectedRouteId}:${activeDirection}` : null;

  // Load selected direction detail
  useEffect(() => {
    if (!directionId) return;
    let active = true;
    setLoadingDirection(true);
    setError(null);
    setWarningToast(null);
    setNotice(null);

    api
      .getDirection(directionId)
      .then((detail) => {
        if (!active) return;
        setDirectionDetail(detail);
        setVisits(detail.visits);
        setSelectedSegmentIndex(detail.visits.length >= 2 ? 1 : null);
        setIsDirty(false);
      })
      .catch((err) => {
        if (!active) return;
        setDirectionDetail(null);
        setVisits([]);
        setSelectedSegmentIndex(null);
        setError(isApiError(err) ? err.message : 'Không thể tải chiều tuyến.');
      })
      .finally(() => {
        if (active) setLoadingDirection(false);
      });

    return () => {
      active = false;
    };
  }, [api, directionId]);

  // Search stops to append
  useEffect(() => {
    const q = stopSearch.trim();
    if (!q) {
      setStopResults([]);
      return;
    }
    let active = true;
    setSearchingStops(true);
    api
      .listStops({ q, limit: 15, offset: 0 })
      .then((res) => {
        if (active) setStopResults(res.items);
      })
      .catch(() => {
        if (active) setStopResults([]);
      })
      .finally(() => {
        if (active) setSearchingStops(false);
      });
    return () => {
      active = false;
    };
  }, [api, stopSearch]);

  const updateRouteSelection = (nextRouteId: number, nextDir: 0 | 1) => {
    setSelectedRouteId(nextRouteId);
    setActiveDirection(nextDir);
    setSearchParams({ routeId: String(nextRouteId), direction: String(nextDir) });
  };

  const applySegmentPoints = useCallback((segmentIdx: number, nextPoints: LatLng[]) => {
    const serialized = serializePathPoints(nextPoints);
    const lengthMeters = computePolylineMeters(nextPoints);
    setVisits((prev) =>
      prev.map((visit, idx) =>
        idx === segmentIdx
          ? { ...visit, pathPoints: serialized, lengthMeters }
          : visit,
      ),
    );
    setIsDirty(true);
  }, []);

  const handleMoveVisit = (index: number, delta: -1 | 1) => {
    const target = index + delta;
    if (target < 0 || target >= visits.length) return;
    const next = [...visits];
    const [moved] = next.splice(index, 1);
    next.splice(target, 0, moved);

    // Reset affected segments to straight lines so they reflect the new stop connections
    const affected = new Set([index, index + 1, target, target + 1]);
    const refreshed = next.map((visit, idx) => {
      if (idx === 0) {
        return { ...visit, stationOrder: 1, pathPoints: '', lengthMeters: 0 };
      }
      if (affected.has(idx)) {
        const straight = buildStraightLine(
          { lat: next[idx - 1].lat, lng: next[idx - 1].lng },
          { lat: visit.lat, lng: visit.lng },
        );
        return {
          ...visit,
          stationOrder: idx + 1,
          pathPoints: serializePathPoints(straight),
          lengthMeters: computePolylineMeters(straight),
        };
      }
      return { ...visit, stationOrder: idx + 1 };
    });

    setVisits(refreshed);
    setSelectedSegmentIndex(target >= 1 ? target : refreshed.length >= 2 ? 1 : null);
    setIsDirty(true);
  };

  const handleRemoveVisit = (index: number) => {
    const next = visits.filter((_, idx) => idx !== index);
    const normalized = normalizeVisitsOrder(
      next.map((visit, idx) => {
        if (idx === index && idx >= 1) {
          const straight = buildStraightLine(
            { lat: next[idx - 1].lat, lng: next[idx - 1].lng },
            { lat: visit.lat, lng: visit.lng },
          );
          return {
            ...visit,
            pathPoints: serializePathPoints(straight),
            lengthMeters: computePolylineMeters(straight),
          };
        }
        return visit;
      }),
    );

    setVisits(normalized);
    setSelectedSegmentIndex((prev) => {
      if (normalized.length < 2) return null;
      if (prev === null) return 1;
      return Math.min(prev, normalized.length - 1);
    });
    setIsDirty(true);
  };

  const handleAppendStop = (stop: AdminStopDto) => {
    const prevStop = visits[visits.length - 1];
    const straight = prevStop
      ? buildStraightLine(
          { lat: prevStop.lat, lng: prevStop.lng },
          { lat: stop.lat, lng: stop.lng },
        )
      : [];

    const nextVisit: AdminVisitDto = {
      stationOrder: visits.length + 1,
      stopId: stop.id,
      stopName: stop.name,
      stopAddress: stop.address,
      lat: stop.lat,
      lng: stop.lng,
      pathPoints: prevStop ? serializePathPoints(straight) : '',
      lengthMeters: prevStop ? computePolylineMeters(straight) : 0,
    };

    const nextVisits = [...visits, nextVisit];
    setVisits(nextVisits);
    if (nextVisits.length >= 2) {
      setSelectedSegmentIndex(nextVisits.length - 1);
    }
    setStopSearch('');
    setStopResults([]);
    setIsDirty(true);
  };

  const handleSnapSelectedSegment = async () => {
    if (selectedSegmentIndex === null || selectedSegmentIndex < 1) return;
    const fromVisit = visits[selectedSegmentIndex - 1];
    const toVisit = visits[selectedSegmentIndex];
    if (!fromVisit || !toVisit) return;

    setSnappingSegment(true);
    setError(null);
    setWarningToast(null);
    setNotice(null);

    try {
      const result = await api.snapRoute({
        points: [
          { lat: fromVisit.lat, lng: fromVisit.lng },
          { lat: toVisit.lat, lng: toVisit.lng },
        ],
      });

      setVisits((prev) =>
        prev.map((visit, idx) =>
          idx === selectedSegmentIndex
            ? {
                ...visit,
                pathPoints: result.pathPoints,
                lengthMeters: result.lengthMeters,
              }
            : visit,
        ),
      );
      setIsDirty(true);

      if (!result.snapped || result.warning) {
        setWarningToast(
          result.warning ??
            'Không thể kết nối dịch vụ định tuyến; đã dùng đường thẳng dự phòng.',
        );
      } else {
        setNotice(
          `Đã tự động bám đường cho đoạn #${selectedSegmentIndex} (${formatDistance(
            result.lengthMeters,
          )}).`,
        );
      }
    } catch (err) {
      setError(isApiError(err) ? err.message : 'Auto-snap đoạn hình dạng thất bại.');
    } finally {
      setSnappingSegment(false);
    }
  };

  const handleSnapAllSegments = async () => {
    if (visits.length < 2) return;
    setSnappingAll(true);
    setError(null);
    setWarningToast(null);
    setNotice(null);

    let fallbackCount = 0;
    const updated = [...visits];

    try {
      for (let i = 1; i < updated.length; i += 1) {
        const fromVisit = updated[i - 1];
        const toVisit = updated[i];
        const res = await api.snapRoute({
          points: [
            { lat: fromVisit.lat, lng: fromVisit.lng },
            { lat: toVisit.lat, lng: toVisit.lng },
          ],
        });
        updated[i] = {
          ...toVisit,
          pathPoints: res.pathPoints,
          lengthMeters: res.lengthMeters,
        };
        if (!res.snapped || res.warning) {
          fallbackCount += 1;
        }
      }
      setVisits(updated);
      setIsDirty(true);
      if (fallbackCount > 0) {
        setWarningToast(
          `Đã auto-snap toàn chiều, nhưng ${fallbackCount} đoạn phải dùng đường thẳng dự phòng.`,
        );
      } else {
        setNotice(`Đã auto-snap bám đường bộ cho toàn bộ ${updated.length - 1} đoạn.`);
      }
    } catch (err) {
      setError(isApiError(err) ? err.message : 'Auto-snap toàn chiều thất bại.');
    } finally {
      setSnappingAll(false);
    }
  };

  const selectedVisit =
    selectedSegmentIndex !== null ? (visits[selectedSegmentIndex] ?? null) : null;
  const previousVisit =
    selectedSegmentIndex !== null && selectedSegmentIndex >= 1
      ? (visits[selectedSegmentIndex - 1] ?? null)
      : null;

  const selectedVertices: LatLng[] = selectedVisit
    ? (() => {
        const parsed = parsePathPoints(selectedVisit.pathPoints);
        if (parsed.length >= 2) return parsed;
        if (previousVisit) {
          return buildStraightLine(
            { lat: previousVisit.lat, lng: previousVisit.lng },
            { lat: selectedVisit.lat, lng: selectedVisit.lng },
          );
        }
        return [];
      })()
    : [];

  const handleInsertVertex = useCallback(
    (vertex: LatLng) => {
      if (selectedSegmentIndex === null || selectedSegmentIndex < 1) return;
      const nextPoints = insertVertex(selectedVertices, vertex);
      applySegmentPoints(selectedSegmentIndex, nextPoints);
    },
    [selectedSegmentIndex, selectedVertices, applySegmentPoints],
  );

  const handleMoveVertex = useCallback(
    (vertexIndex: number, nextPos: LatLng) => {
      if (selectedSegmentIndex === null || selectedSegmentIndex < 1) return;
      const nextPoints = moveVertex(selectedVertices, vertexIndex, nextPos);
      applySegmentPoints(selectedSegmentIndex, nextPoints);
    },
    [selectedSegmentIndex, selectedVertices, applySegmentPoints],
  );

  const handleRemoveVertex = useCallback(
    (vertexIndex: number) => {
      if (selectedSegmentIndex === null || selectedSegmentIndex < 1) return;
      if (selectedVertices.length <= 2) {
        setWarningToast('Mỗi đoạn hình dạng cần giữ tối thiểu 2 đỉnh toạ độ.');
        return;
      }
      const nextPoints = removeVertex(selectedVertices, vertexIndex);
      applySegmentPoints(selectedSegmentIndex, nextPoints);
    },
    [selectedSegmentIndex, selectedVertices, applySegmentPoints],
  );

  const handleResetStraightLine = () => {
    if (selectedSegmentIndex === null || !previousVisit || !selectedVisit) return;
    const straight = buildStraightLine(
      { lat: previousVisit.lat, lng: previousVisit.lng },
      { lat: selectedVisit.lat, lng: selectedVisit.lng },
    );
    applySegmentPoints(selectedSegmentIndex, straight);
    setNotice(`Đã đặt lại đoạn #${selectedSegmentIndex} thành đường thẳng.`);
  };

  const handleManualAddVertex = () => {
    const lat = Number(newVertexLat);
    const lng = Number(newVertexLng);
    if (!Number.isFinite(lat) || !Number.isFinite(lng)) {
      setError('Vui lòng nhập vĩ độ và kinh độ hợp lệ để chèn đỉnh.');
      return;
    }
    setError(null);
    handleInsertVertex({ lat, lng });
    setNewVertexLat('');
    setNewVertexLng('');
  };

  const handleSaveDirection = async () => {
    if (!directionId) return;
    setSaving(true);
    setError(null);
    setNotice(null);
    try {
      const saved = await api.updateDirectionVisits(directionId, {
        visits: visits.map((visit, idx) => ({
          stopId: visit.stopId,
          pathPoints: idx === 0 ? '' : visit.pathPoints,
        })),
      });
      setDirectionDetail(saved);
      setVisits(saved.visits);
      setIsDirty(false);
      setNotice(`Đã lưu ${saved.visits.length} lượt trạm cho ${saved.id}.`);
    } catch (err) {
      setError(isApiError(err) ? err.message : 'Không thể lưu chiều tuyến.');
    } finally {
      setSaving(false);
    }
  };

  return (
    <div className="mx-auto max-w-7xl space-y-5">
      {/* Header */}
      <div className="flex flex-col gap-3 lg:flex-row lg:items-center lg:justify-between">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-slate-900">
            Chiều &amp; Lộ trình
          </h1>
          <p className="text-sm text-slate-500">
            Biên tập thứ tự Lượt trạm và Đoạn hình dạng (Auto-snap bám đường bộ hoặc chỉnh tay đỉnh
            polyline).
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <button
            type="button"
            onClick={() => void handleSnapAllSegments()}
            disabled={snappingAll || visits.length < 2}
            className="inline-flex items-center gap-2 rounded-xl border border-amber-300 bg-amber-50 px-3.5 py-2 text-sm font-semibold text-amber-900 hover:bg-amber-100 disabled:opacity-50"
          >
            <Sparkles className="h-4 w-4" />
            <span>{snappingAll ? 'Đang auto-snap...' : 'Auto-snap toàn chiều'}</span>
          </button>

          <button
            type="button"
            onClick={() => void handleSaveDirection()}
            disabled={saving || !directionId}
            className="inline-flex items-center gap-2 rounded-xl bg-[#006B46] px-4 py-2 text-sm font-semibold text-white hover:bg-[#005738] disabled:opacity-50"
          >
            <Save className="h-4 w-4" />
            <span>
              {saving ? 'Đang lưu...' : isDirty ? 'Lưu chiều tuyến *' : 'Lưu chiều tuyến'}
            </span>
          </button>
        </div>
      </div>

      {/* Route Selector + Direction Tabs */}
      <div className="flex flex-col gap-3 rounded-2xl border border-slate-200 bg-white p-4 sm:flex-row sm:items-center sm:justify-between">
        <div className="flex flex-1 flex-wrap items-center gap-3">
          <label htmlFor="direction-route-select" className="text-sm font-medium text-slate-700">
            Chọn Tuyến:
          </label>
          <select
            id="direction-route-select"
            aria-label="Chọn Tuyến"
            disabled={loadingRoutes}
            value={selectedRouteId ?? ''}
            onChange={(e) => {
              const id = Number(e.target.value);
              if (Number.isFinite(id) && id > 0) {
                updateRouteSelection(id, activeDirection);
              }
            }}
            className="min-w-64 flex-1 rounded-xl border border-slate-300 bg-white px-3 py-2 text-sm font-medium text-slate-900 outline-none focus:border-[#006B46]"
          >
            {routes.map((route) => (
              <option key={route.id} value={route.id}>
                Tuyến {route.routeNo} — {route.name}
              </option>
            ))}
          </select>
        </div>

        <div className="inline-flex rounded-xl bg-slate-100 p-1" role="tablist">
          {([0, 1] as const).map((dir) => (
            <button
              key={dir}
              type="button"
              role="tab"
              aria-selected={activeDirection === dir}
              onClick={() => {
                if (selectedRouteId !== null) {
                  updateRouteSelection(selectedRouteId, dir);
                }
              }}
              className={`rounded-lg px-4 py-1.5 text-sm font-semibold transition-colors ${
                activeDirection === dir
                  ? 'bg-[#006B46] text-white shadow-xs'
                  : 'text-slate-600 hover:text-slate-900'
              }`}
            >
              {dir === 0 ? 'Chiều đi' : 'Chiều về'}
            </button>
          ))}
        </div>
      </div>

      {directionDetail && (
        <div className="flex flex-wrap items-center justify-between gap-2 rounded-xl border border-emerald-200/70 bg-white px-4 py-2.5 text-sm">
          <div className="flex items-center gap-2 font-medium text-slate-800">
            <RouteIcon className="h-4 w-4 text-[#006B46]" />
            <span>{directionDetail.id}</span>
            <span className="text-slate-400">·</span>
            <span>{directionDetail.name}</span>
          </div>
          <div className="text-xs text-slate-500">
            {visits.length} lượt trạm · {Math.max(0, visits.length - 1)} đoạn hình dạng
          </div>
        </div>
      )}

      {warningToast && (
        <div
          role="status"
          className="flex items-start justify-between gap-3 rounded-xl border border-amber-300 bg-amber-50 px-4 py-3 text-sm text-amber-900"
        >
          <div className="flex items-start gap-2">
            <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0 text-amber-600" />
            <span>{warningToast}</span>
          </div>
          <button
            type="button"
            onClick={() => setWarningToast(null)}
            className="text-xs font-medium underline"
          >
            Ẩn
          </button>
        </div>
      )}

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

      {/* Main Split Editor */}
      <div className="grid grid-cols-1 gap-5 lg:grid-cols-12">
        {/* Left: Ordered Visits + Append Stop */}
        <div className="flex flex-col gap-4 lg:col-span-5">
          <div className="overflow-hidden rounded-2xl border border-slate-200 bg-white">
            <div className="border-b border-slate-100 px-4 py-3">
              <h2 className="text-sm font-semibold text-slate-900">
                Danh sách Lượt trạm ({visits.length})
              </h2>
              <p className="text-xs text-slate-500">
                Chọn lượt trạm từ #2 trở đi để chỉnh Đoạn hình dạng đi tới trạm đó.
              </p>
            </div>

            <div className="max-h-[420px] divide-y divide-slate-100 overflow-y-auto">
              {loadingDirection ? (
                <div className="px-4 py-8 text-center text-sm text-slate-500">
                  Đang tải lượt trạm...
                </div>
              ) : visits.length === 0 ? (
                <div className="px-4 py-8 text-center text-sm text-slate-500">
                  Chiều tuyến chưa có lượt trạm nào. Hãy tìm và thêm trạm bên dưới.
                </div>
              ) : (
                visits.map((visit, idx) => {
                  const isSelected = selectedSegmentIndex === idx;
                  const vertexCount = idx === 0 ? 0 : parsePathPoints(visit.pathPoints).length;
                  return (
                    <div
                      key={`${visit.stopId}-${idx}`}
                      className={`flex items-center justify-between gap-2 px-3.5 py-2.5 transition-colors ${
                        isSelected ? 'bg-amber-50/80' : 'hover:bg-slate-50'
                      }`}
                    >
                      <button
                        type="button"
                        onClick={() => {
                          if (idx >= 1) setSelectedSegmentIndex(idx);
                        }}
                        disabled={idx === 0}
                        className="flex min-w-0 flex-1 items-start gap-2.5 text-left disabled:cursor-default"
                      >
                        <span
                          className={`mt-0.5 inline-flex h-6 w-6 shrink-0 items-center justify-center rounded-full text-xs font-bold ${
                            isSelected
                              ? 'bg-amber-600 text-white'
                              : 'bg-[#006B46] text-white'
                          }`}
                        >
                          {idx + 1}
                        </span>
                        <div className="min-w-0">
                          <div className="truncate text-sm font-semibold text-slate-900">
                            {visit.stopName}
                          </div>
                          <div className="text-xs text-slate-500">
                            {idx === 0
                              ? 'Trạm đầu chiều (không có đoạn hình dạng)'
                              : `Đoạn #${idx}: ${vertexCount} đỉnh · ${formatDistance(
                                  visit.lengthMeters,
                                )}`}
                          </div>
                        </div>
                      </button>

                      <div className="flex shrink-0 items-center gap-1">
                        <button
                          type="button"
                          onClick={() => handleMoveVisit(idx, -1)}
                          disabled={idx === 0}
                          aria-label={`Di chuyển lên ${visit.stopName}`}
                          className="rounded-lg border border-slate-200 p-1 text-slate-600 hover:bg-slate-100 disabled:opacity-35"
                        >
                          <ArrowUp className="h-3.5 w-3.5" />
                        </button>
                        <button
                          type="button"
                          onClick={() => handleMoveVisit(idx, 1)}
                          disabled={idx === visits.length - 1}
                          aria-label={`Di chuyển xuống ${visit.stopName}`}
                          className="rounded-lg border border-slate-200 p-1 text-slate-600 hover:bg-slate-100 disabled:opacity-35"
                        >
                          <ArrowDown className="h-3.5 w-3.5" />
                        </button>
                        <button
                          type="button"
                          onClick={() => handleRemoveVisit(idx)}
                          aria-label={`Xoá lượt trạm ${visit.stopName}`}
                          className="rounded-lg border border-red-200 p-1 text-[#BA1A1A] hover:bg-red-50"
                        >
                          <Trash2 className="h-3.5 w-3.5" />
                        </button>
                      </div>
                    </div>
                  );
                })
              )}
            </div>

            {/* Append Stop Search */}
            <div className="border-t border-slate-100 bg-slate-50/70 p-3.5">
              <label
                htmlFor="append-stop-search"
                className="mb-1.5 block text-xs font-semibold text-slate-700"
              >
                Thêm trạm vào cuối chiều tuyến
              </label>
              <div className="relative">
                <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" />
                <input
                  id="append-stop-search"
                  type="search"
                  value={stopSearch}
                  onChange={(e) => setStopSearch(e.target.value)}
                  placeholder="Tìm tên trạm để thêm..."
                  className="w-full rounded-xl border border-slate-300 bg-white py-2 pl-9 pr-3 text-sm outline-none focus:border-[#006B46]"
                />
              </div>

              {searchingStops && (
                <div className="mt-2 text-xs text-slate-500">Đang tìm trạm...</div>
              )}

              {stopResults.length > 0 && (
                <ul className="mt-2 max-h-40 divide-y divide-slate-100 overflow-y-auto rounded-xl border border-slate-200 bg-white">
                  {stopResults.map((stop) => (
                    <li key={stop.id}>
                      <button
                        type="button"
                        onClick={() => handleAppendStop(stop)}
                        className="flex w-full items-center justify-between gap-2 px-3 py-2 text-left text-xs hover:bg-emerald-50"
                      >
                        <div className="min-w-0">
                          <div className="truncate font-semibold text-slate-800">{stop.name}</div>
                          <div className="truncate text-slate-500">{stop.address}</div>
                        </div>
                        <span className="inline-flex shrink-0 items-center gap-1 rounded-md bg-emerald-50 px-2 py-0.5 font-semibold text-[#006B46]">
                          <Plus className="h-3 w-3" />
                          Thêm
                        </span>
                      </button>
                    </li>
                  ))}
                </ul>
              )}
            </div>
          </div>
        </div>

        {/* Right: Segment Toolbar + Map + Manual Vertex Controls */}
        <div className="flex flex-col gap-4 lg:col-span-7">
          {selectedSegmentIndex !== null && previousVisit && selectedVisit && (
            <div className="rounded-2xl border border-amber-200 bg-white p-4 space-y-3">
              <div className="flex flex-col gap-2 sm:flex-row sm:items-center sm:justify-between">
                <div>
                  <div className="text-xs font-semibold uppercase tracking-wide text-amber-700">
                    Đoạn hình dạng #{selectedSegmentIndex}
                  </div>
                  <div className="text-sm font-semibold text-slate-900">
                    {previousVisit.stopName} → {selectedVisit.stopName}
                  </div>
                  <div className="text-xs text-slate-500">
                    {selectedVertices.length} đỉnh ·{' '}
                    {formatDistance(
                      selectedVisit.lengthMeters || computePolylineMeters(selectedVertices),
                    )}
                  </div>
                </div>

                <div className="flex flex-wrap items-center gap-2">
                  <button
                    type="button"
                    onClick={() => void handleSnapSelectedSegment()}
                    disabled={snappingSegment}
                    className="inline-flex items-center gap-1.5 rounded-xl bg-[#006B46] px-3.5 py-2 text-xs font-semibold text-white hover:bg-[#005738] disabled:opacity-50"
                  >
                    <Wand2 className="h-3.5 w-3.5" />
                    <span>
                      {snappingSegment ? 'Đang bám đường...' : 'Auto-snap bám đường bộ'}
                    </span>
                  </button>

                  <button
                    type="button"
                    onClick={handleResetStraightLine}
                    className="inline-flex items-center gap-1.5 rounded-xl border border-slate-200 bg-white px-3 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-50"
                  >
                    <Minus className="h-3.5 w-3.5" />
                    <span>Đường thẳng</span>
                  </button>
                </div>
              </div>

              {/* Manual Vertex Editor Controls */}
              <div className="rounded-xl border border-slate-200 bg-slate-50/70 p-3 space-y-2.5">
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <span className="text-xs font-semibold text-slate-700">
                    Chỉnh tay đỉnh polyline ({selectedVertices.length} đỉnh)
                  </span>
                  <div className="flex flex-wrap items-center gap-1.5">
                    <input
                      type="number"
                      step="any"
                      aria-label="Vĩ độ đỉnh mới"
                      value={newVertexLat}
                      onChange={(e) => setNewVertexLat(e.target.value)}
                      placeholder="Lat (VD: 10.775)"
                      className="w-32 rounded-lg border border-slate-300 bg-white px-2 py-1 text-xs outline-none focus:border-[#006B46]"
                    />
                    <input
                      type="number"
                      step="any"
                      aria-label="Kinh độ đỉnh mới"
                      value={newVertexLng}
                      onChange={(e) => setNewVertexLng(e.target.value)}
                      placeholder="Lng (VD: 106.701)"
                      className="w-32 rounded-lg border border-slate-300 bg-white px-2 py-1 text-xs outline-none focus:border-[#006B46]"
                    />
                    <button
                      type="button"
                      onClick={handleManualAddVertex}
                      className="inline-flex items-center gap-1 rounded-lg bg-amber-600 px-2.5 py-1 text-xs font-semibold text-white hover:bg-amber-700"
                    >
                      <Plus className="h-3 w-3" />
                      <span>Chèn đỉnh</span>
                    </button>
                  </div>
                </div>

                <div className="flex max-h-24 flex-wrap gap-1.5 overflow-y-auto">
                  {selectedVertices.map((pt, vIdx) => (
                    <span
                      key={`${vIdx}-${pt.lat}-${pt.lng}`}
                      className="inline-flex items-center gap-1.5 rounded-lg border border-slate-200 bg-white px-2 py-1 font-mono text-[11px] text-slate-700"
                    >
                      <span>
                        #{vIdx + 1}: {pt.lng},{pt.lat}
                      </span>
                      <button
                        type="button"
                        onClick={() => handleRemoveVertex(vIdx)}
                        disabled={selectedVertices.length <= 2}
                        aria-label={`Xoá đỉnh ${vIdx + 1}`}
                        className="rounded text-slate-400 hover:text-[#BA1A1A] disabled:opacity-30"
                      >
                        ×
                      </button>
                    </span>
                  ))}
                </div>
              </div>
            </div>
          )}

          <DirectionMapEditor
            directionKey={directionId ?? 'none'}
            visits={visits}
            selectedSegmentIndex={selectedSegmentIndex}
            onSelectSegment={(idx) => setSelectedSegmentIndex(idx)}
            onInsertVertex={handleInsertVertex}
            onMoveVertex={handleMoveVertex}
            onRemoveVertex={handleRemoveVertex}
          />
        </div>
      </div>
    </div>
  );
}
