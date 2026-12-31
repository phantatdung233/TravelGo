import { useCallback, useEffect, useRef, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { AlertCircle, AlertTriangle, Save, Sparkles } from 'lucide-react';
import { isApiError } from '../api/client';
import type {
  AdminRouteDto,
  AdminStopDto,
  AdminVisitDto,
  LatLng,
} from '../api/types';
import { DirectionMapEditor } from '../components/DirectionMapEditor';
import { DirectionSegmentPanel } from '../components/DirectionSegmentPanel';
import { DirectionVisitsPanel } from '../components/DirectionVisitsPanel';
import { RoutePickerDropdown } from '../components/RoutePickerDropdown';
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

const BATCH_SNAP_DELAY_MS = 200;

function sleep(ms: number): Promise<void> {
  return new Promise((resolve) => window.setTimeout(resolve, ms));
}

function normalizeVisitsOrder(
  visits: AdminVisitDto[],
  baseOrder: number,
): AdminVisitDto[] {
  return visits.map((visit, idx) => {
    const stationOrder = baseOrder + idx;
    if (idx === 0) {
      return {
        ...visit,
        stationOrder,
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
        stationOrder,
        pathPoints: serializePathPoints(straight),
        lengthMeters: computePolylineMeters(straight),
      };
    }
    return {
      ...visit,
      stationOrder,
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

  const [visits, setVisits] = useState<AdminVisitDto[]>([]);
  const [stationOrderBase, setStationOrderBase] = useState<number>(0);
  const [selectedSegmentIndex, setSelectedSegmentIndex] = useState<number | null>(null);
  const [focusSignal, setFocusSignal] = useState<number>(0);
  const [editMode, setEditMode] = useState<boolean>(false);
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

  const directionSessionRef = useRef(0);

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
        setError(isApiError(err) ? err.message : 'Không tải được danh sách tuyến.');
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
    directionSessionRef.current += 1;
    const session = directionSessionRef.current;

    if (!directionId) return;
    let active = true;
    setLoadingDirection(true);
    setError(null);
    setWarningToast(null);
    setNotice(null);
    setEditMode(false);
    setSnappingSegment(false);
    setSnappingAll(false);

    api
      .getDirection(directionId)
      .then((detail) => {
        if (!active || directionSessionRef.current !== session) return;
        setVisits(detail.visits);
        setStationOrderBase(detail.visits.length > 0 ? detail.visits[0].stationOrder : 0);
        setSelectedSegmentIndex(detail.visits.length >= 2 ? 1 : null);
        setIsDirty(false);
      })
      .catch((err) => {
        if (!active || directionSessionRef.current !== session) return;
        setVisits([]);
        setStationOrderBase(0);
        setSelectedSegmentIndex(null);
        setError(isApiError(err) ? err.message : 'Không tải được chiều tuyến.');
      })
      .finally(() => {
        if (active && directionSessionRef.current === session) {
          setLoadingDirection(false);
        }
      });

    return () => {
      active = false;
      directionSessionRef.current += 1;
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
    if (snappingAll) return;
    setSelectedRouteId(nextRouteId);
    setActiveDirection(nextDir);
    setSearchParams({ routeId: String(nextRouteId), direction: String(nextDir) });
  };

  const handleSelectSegmentAndFocus = useCallback((idx: number) => {
    setSelectedSegmentIndex(idx);
    setFocusSignal((n) => n + 1);
  }, []);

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

    const affected = new Set([index, index + 1, target, target + 1]);
    const refreshed = next.map((visit, idx) => {
      const stationOrder = stationOrderBase + idx;
      if (idx === 0) {
        return { ...visit, stationOrder, pathPoints: '', lengthMeters: 0 };
      }
      if (affected.has(idx)) {
        const straight = buildStraightLine(
          { lat: next[idx - 1].lat, lng: next[idx - 1].lng },
          { lat: visit.lat, lng: visit.lng },
        );
        return {
          ...visit,
          stationOrder,
          pathPoints: serializePathPoints(straight),
          lengthMeters: computePolylineMeters(straight),
        };
      }
      return { ...visit, stationOrder };
    });

    setVisits(refreshed);
    const nextSeg = target >= 1 ? target : refreshed.length >= 2 ? 1 : null;
    setSelectedSegmentIndex(nextSeg);
    if (nextSeg !== null) setFocusSignal((n) => n + 1);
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
      stationOrderBase,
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
      stationOrder: stationOrderBase + visits.length,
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
      setFocusSignal((n) => n + 1);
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

    const session = directionSessionRef.current;
    const targetIndex = selectedSegmentIndex;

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
      if (directionSessionRef.current !== session) return;

      setVisits((prev) =>
        prev.map((visit, idx) =>
          idx === targetIndex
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
        setWarningToast(result.warning ?? 'Đã dùng đường thẳng dự phòng.');
      } else {
        setNotice(`Đã bám đường đoạn #${targetIndex} (${formatDistance(result.lengthMeters)}).`);
      }
    } catch (err) {
      if (directionSessionRef.current !== session) return;
      setError(isApiError(err) ? err.message : 'Auto-snap thất bại.');
    } finally {
      if (directionSessionRef.current === session) {
        setSnappingSegment(false);
      }
    }
  };

  const handleSnapAllSegments = async () => {
    if (visits.length < 2) return;
    const session = directionSessionRef.current;

    setSnappingAll(true);
    setError(null);
    setWarningToast(null);
    setNotice(null);

    const updated = [...visits];
    let snappedCount = 0;
    let stoppedReason: string | null = null;
    let stoppedAtSegment: number | null = null;

    try {
      for (let i = 1; i < updated.length; i += 1) {
        if (directionSessionRef.current !== session) return;
        if (i > 1) {
          await sleep(BATCH_SNAP_DELAY_MS);
          if (directionSessionRef.current !== session) return;
        }
        const fromVisit = updated[i - 1];
        const toVisit = updated[i];
        const res = await api.snapRoute({
          points: [
            { lat: fromVisit.lat, lng: fromVisit.lng },
            { lat: toVisit.lat, lng: toVisit.lng },
          ],
        });
        if (directionSessionRef.current !== session) return;

        updated[i] = {
          ...toVisit,
          pathPoints: res.pathPoints,
          lengthMeters: res.lengthMeters,
        };

        if (!res.snapped) {
          stoppedReason = res.warning ?? 'Dịch vụ định tuyến tạm lỗi.';
          stoppedAtSegment = i;
          break;
        }
        snappedCount += 1;
      }

      if (directionSessionRef.current !== session) return;

      setVisits(updated);
      setIsDirty(true);

      if (stoppedAtSegment !== null) {
        setWarningToast(
          `Dừng tại đoạn #${stoppedAtSegment} (${snappedCount}/${updated.length - 1}): ${stoppedReason}`,
        );
      } else {
        setNotice(`Đã bám đường ${updated.length - 1} đoạn.`);
      }
    } catch (err) {
      if (directionSessionRef.current !== session) return;
      if (snappedCount > 0) {
        setVisits(updated);
        setIsDirty(true);
      }
      setError(isApiError(err) ? err.message : 'Auto-snap toàn chiều thất bại.');
    } finally {
      if (directionSessionRef.current === session) {
        setSnappingAll(false);
      }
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
        setWarningToast('Cần giữ tối thiểu 2 đỉnh.');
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
    setNotice(`Đã đặt đoạn #${selectedSegmentIndex} về đường thẳng.`);
  };

  const handleManualAddVertex = () => {
    const latText = newVertexLat.trim();
    const lngText = newVertexLng.trim();
    if (latText === '' || lngText === '') {
      setError('Vui lòng nhập vĩ độ và kinh độ hợp lệ để chèn đỉnh.');
      return;
    }
    const lat = Number(latText);
    const lng = Number(lngText);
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
      setVisits(saved.visits);
      setStationOrderBase(saved.visits.length > 0 ? saved.visits[0].stationOrder : 0);
      setIsDirty(false);
      setNotice(`Đã lưu ${saved.visits.length} trạm.`);
    } catch (err) {
      setError(isApiError(err) ? err.message : 'Không lưu được chiều tuyến.');
    } finally {
      setSaving(false);
    }
  };

  return (
    <div className="flex flex-col gap-3 lg:h-[calc(100vh-2rem)]">
      {/* Single Slim Unified Top Bar */}
      <div className="flex shrink-0 flex-wrap items-center gap-2.5 rounded-2xl border border-[#BCCABC]/70 bg-white px-3.5 py-2.5">
        <RoutePickerDropdown
          routes={routes}
          selectedRouteId={selectedRouteId}
          disabled={loadingRoutes || snappingAll}
          onSelect={(id) => updateRouteSelection(id, activeDirection)}
        />

        <div className="inline-flex rounded-full bg-[#E3EAE0] p-1" role="tablist">
          {([0, 1] as const).map((dir) => {
            const selected = activeDirection === dir;
            return (
              <button
                key={dir}
                type="button"
                role="tab"
                disabled={snappingAll}
                aria-selected={selected}
                onClick={() => {
                  if (selectedRouteId !== null) {
                    updateRouteSelection(selectedRouteId, dir);
                  }
                }}
                className={`inline-flex items-center gap-1.5 rounded-full px-3.5 py-1 text-xs font-semibold transition-colors disabled:opacity-50 ${
                  selected
                    ? 'bg-[#0CA656] text-white'
                    : 'text-[#3D4A3F] hover:text-[#161D17]'
                }`}
              >
                <span
                  className={`h-2 w-2 rounded-full border ${
                    dir === 0 ? 'bg-[#1E88E5]' : 'bg-[#F59E0B]'
                  } ${selected ? 'border-white/90' : 'border-white'}`}
                />
                <span>{dir === 0 ? 'Chiều đi' : 'Chiều về'}</span>
              </button>
            );
          })}
        </div>

        <div className="ml-auto flex flex-wrap items-center gap-2">
          <button
            type="button"
            onClick={() => void handleSnapAllSegments()}
            disabled={snappingAll || snappingSegment || visits.length < 2}
            className="inline-flex items-center gap-1.5 rounded-full border border-amber-300 bg-amber-50 px-3 py-1.5 text-xs font-semibold text-amber-900 transition hover:bg-amber-100 disabled:opacity-50"
          >
            <Sparkles className="h-3.5 w-3.5" />
            <span>{snappingAll ? 'Đang snap...' : 'Auto-snap toàn chiều'}</span>
          </button>

          <button
            type="button"
            onClick={() => void handleSaveDirection()}
            disabled={saving || snappingAll || !directionId}
            className="inline-flex items-center gap-1.5 rounded-full bg-[#0CA656] px-4 py-1.5 text-xs font-semibold text-white transition hover:bg-[#0A8F49] disabled:opacity-50"
          >
            <Save className="h-3.5 w-3.5" />
            <span>
              {saving ? 'Đang lưu...' : isDirty ? 'Lưu chiều tuyến *' : 'Lưu chiều tuyến'}
            </span>
          </button>
        </div>
      </div>

      {/* Compact inline feedback banners */}
      {warningToast && (
        <div
          role="status"
          className="flex shrink-0 items-center justify-between gap-3 rounded-2xl border border-amber-300 bg-amber-50 px-4 py-2 text-xs font-medium text-amber-900"
        >
          <div className="flex items-center gap-2">
            <AlertTriangle className="h-4 w-4 shrink-0 text-amber-600" />
            <span>{warningToast}</span>
          </div>
          <button
            type="button"
            onClick={() => setWarningToast(null)}
            className="font-semibold underline"
          >
            Ẩn
          </button>
        </div>
      )}

      {notice && (
        <div
          role="status"
          className="flex shrink-0 items-center justify-between rounded-2xl border border-[#0CA656]/25 bg-[#BBEFC4]/45 px-4 py-2 text-xs font-medium text-[#1A4627]"
        >
          <span>{notice}</span>
          <button
            type="button"
            onClick={() => setNotice(null)}
            className="font-semibold underline"
          >
            Ẩn
          </button>
        </div>
      )}

      {error && (
        <div
          role="alert"
          className="flex shrink-0 items-center gap-2 rounded-2xl border border-red-200 bg-red-50 px-4 py-2 text-xs font-medium text-[#BA1A1A]"
        >
          <AlertCircle className="h-4 w-4 shrink-0" />
          <span>{error}</span>
        </div>
      )}

      {/* Full-Height Split Workspace: Stop Timeline (left) + Full Map with Floating Segment Card (right) */}
      <div className="grid min-h-0 flex-1 grid-cols-1 gap-3 lg:grid-cols-12">
        <DirectionVisitsPanel
          visits={visits}
          loadingDirection={loadingDirection}
          disabled={snappingAll}
          selectedSegmentIndex={selectedSegmentIndex}
          onSelectSegment={handleSelectSegmentAndFocus}
          onMoveVisit={handleMoveVisit}
          onRemoveVisit={handleRemoveVisit}
          stopSearch={stopSearch}
          onStopSearchChange={setStopSearch}
          searchingStops={searchingStops}
          stopResults={stopResults}
          onAppendStop={handleAppendStop}
        />

        <div className="min-h-[520px] lg:col-span-8 xl:col-span-9">
          <DirectionMapEditor
            directionKey={directionId ?? 'none'}
            visits={visits}
            selectedSegmentIndex={selectedSegmentIndex}
            editMode={editMode}
            focusSignal={focusSignal}
            onSelectSegment={handleSelectSegmentAndFocus}
            onInsertVertex={handleInsertVertex}
            onMoveVertex={handleMoveVertex}
            onRemoveVertex={handleRemoveVertex}
            bottomOverlay={
              selectedSegmentIndex !== null && previousVisit && selectedVisit ? (
                <DirectionSegmentPanel
                  segmentIndex={selectedSegmentIndex}
                  totalSegments={Math.max(0, visits.length - 1)}
                  previousVisit={previousVisit}
                  selectedVisit={selectedVisit}
                  selectedVertices={selectedVertices}
                  editMode={editMode}
                  snappingSegment={snappingSegment}
                  disabled={snappingAll}
                  newVertexLat={newVertexLat}
                  newVertexLng={newVertexLng}
                  onToggleEditMode={() => setEditMode((prev) => !prev)}
                  onSelectSegment={handleSelectSegmentAndFocus}
                  onNewVertexLatChange={setNewVertexLat}
                  onNewVertexLngChange={setNewVertexLng}
                  onSnapSegment={() => void handleSnapSelectedSegment()}
                  onResetStraightLine={handleResetStraightLine}
                  onManualAddVertex={handleManualAddVertex}
                  onRemoveVertex={handleRemoveVertex}
                />
              ) : undefined
            }
          />
        </div>
      </div>
    </div>
  );
}
