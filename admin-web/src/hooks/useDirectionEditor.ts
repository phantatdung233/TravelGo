import { useCallback, useEffect, useMemo, useRef, useState, type SetStateAction } from 'react';
import { useSearchParams } from 'react-router-dom';
import { getApiErrorMessage } from '../api/client';
import type {
  AdminRouteDto,
  AdminStopDto,
  AdminVisitDto,
  LatLng,
} from '../api/types';
import { useApiClient } from '../context/ApiContext';
import {
  appendDirectionStop,
  moveDirectionVisit,
  removeDirectionVisit,
  resolveSegmentVertices,
} from '../utils/directionVisits';
import {
  buildStraightLine,
  computePolylineMeters,
  insertVertex,
  moveVertex,
  removeVertex,
  serializePathPoints,
} from '../utils/pathPointsUtils';
import { useDirectionSnap } from './useDirectionSnap';

export function useDirectionEditor() {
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

  const [error, setError] = useState<string | null>(null);
  const [warningToast, setWarningToast] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  const directionSessionRef = useRef(0);
  const isMountedRef = useRef(true);

  useEffect(() => {
    isMountedRef.current = true;
    return () => {
      isMountedRef.current = false;
    };
  }, []);

  const applySnappedVisits = useCallback((updater: SetStateAction<AdminVisitDto[]>) => {
    setVisits(updater);
    setIsDirty(true);
  }, []);

  const snapFeedback = useMemo(
    () => ({
      clear: () => {
        setError(null);
        setWarningToast(null);
        setNotice(null);
      },
      onError: (message: string) => setError(message),
      onWarning: (message: string) => setWarningToast(message),
      onNotice: (message: string) => setNotice(message),
    }),
    [],
  );

  const {
    snappingSegment,
    snappingAll,
    resetSnapping,
    snapSelectedSegment,
    snapAllSegments,
  } = useDirectionSnap({
    api,
    visits,
    selectedSegmentIndex,
    sessionRef: directionSessionRef,
    onApplyVisits: applySnappedVisits,
    feedback: snapFeedback,
  });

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
        setError(getApiErrorMessage(err, 'Không tải được danh sách tuyến.'));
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

  useEffect(() => {
    directionSessionRef.current += 1;
    const session = directionSessionRef.current;

    if (!directionId) return;
    let active = true;
    setLoadingDirection(true);
    setSaving(false);
    setError(null);
    setWarningToast(null);
    setNotice(null);
    setEditMode(false);
    resetSnapping();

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
        setError(getApiErrorMessage(err, 'Không tải được chiều tuyến.'));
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
  }, [api, directionId, resetSnapping]);

  const updateRouteSelection = useCallback(
    (nextRouteId: number, nextDir: 0 | 1) => {
      if (snappingAll || saving) return;
      setSelectedRouteId(nextRouteId);
      setActiveDirection(nextDir);
      setSearchParams({ routeId: String(nextRouteId), direction: String(nextDir) });
    },
    [snappingAll, saving, setSearchParams],
  );

  const selectSegmentAndFocus = useCallback((idx: number) => {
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

  const handleMoveVisit = useCallback(
    (index: number, delta: -1 | 1) => {
      const target = index + delta;
      if (target < 0 || target >= visits.length) return;
      const refreshed = moveDirectionVisit(visits, index, delta, stationOrderBase);
      setVisits(refreshed);
      const nextSeg = target >= 1 ? target : refreshed.length >= 2 ? 1 : null;
      setSelectedSegmentIndex(nextSeg);
      if (nextSeg !== null) setFocusSignal((n) => n + 1);
      setIsDirty(true);
    },
    [visits, stationOrderBase],
  );

  const handleRemoveVisit = useCallback(
    (index: number) => {
      const normalized = removeDirectionVisit(visits, index, stationOrderBase);
      setVisits(normalized);
      setSelectedSegmentIndex((prev) => {
        if (normalized.length < 2) return null;
        if (prev === null) return 1;
        return Math.min(prev, normalized.length - 1);
      });
      setIsDirty(true);
    },
    [visits, stationOrderBase],
  );

  const handleAppendStop = useCallback(
    (stop: AdminStopDto) => {
      const nextVisits = appendDirectionStop(visits, stop, stationOrderBase);
      setVisits(nextVisits);
      if (nextVisits.length >= 2) {
        setSelectedSegmentIndex(nextVisits.length - 1);
        setFocusSignal((n) => n + 1);
      }
      setIsDirty(true);
    },
    [visits, stationOrderBase],
  );

  const selectedVisit =
    selectedSegmentIndex !== null ? (visits[selectedSegmentIndex] ?? null) : null;
  const previousVisit =
    selectedSegmentIndex !== null && selectedSegmentIndex >= 1
      ? (visits[selectedSegmentIndex - 1] ?? null)
      : null;

  const selectedVertices = useMemo(
    () => resolveSegmentVertices(previousVisit, selectedVisit),
    [previousVisit, selectedVisit],
  );

  const handleInsertVertex = useCallback(
    (vertex: LatLng) => {
      if (selectedSegmentIndex === null || selectedSegmentIndex < 1) return;
      applySegmentPoints(selectedSegmentIndex, insertVertex(selectedVertices, vertex));
    },
    [selectedSegmentIndex, selectedVertices, applySegmentPoints],
  );

  const handleMoveVertex = useCallback(
    (vertexIndex: number, nextPos: LatLng) => {
      if (selectedSegmentIndex === null || selectedSegmentIndex < 1) return;
      applySegmentPoints(
        selectedSegmentIndex,
        moveVertex(selectedVertices, vertexIndex, nextPos),
      );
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
      applySegmentPoints(selectedSegmentIndex, removeVertex(selectedVertices, vertexIndex));
    },
    [selectedSegmentIndex, selectedVertices, applySegmentPoints],
  );

  const handleResetStraightLine = useCallback(() => {
    if (selectedSegmentIndex === null || !previousVisit || !selectedVisit) return;
    applySegmentPoints(
      selectedSegmentIndex,
      buildStraightLine(previousVisit, selectedVisit),
    );
    setNotice(`Đã đặt đoạn #${selectedSegmentIndex} về đường thẳng.`);
  }, [selectedSegmentIndex, previousVisit, selectedVisit, applySegmentPoints]);

  const handleManualAddVertex = useCallback(
    (latInput: string, lngInput: string): boolean => {
      const latText = latInput.trim();
      const lngText = lngInput.trim();
      if (latText === '' || lngText === '') {
        setError('Vui lòng nhập vĩ độ và kinh độ hợp lệ để chèn đỉnh.');
        return false;
      }
      const lat = Number(latText);
      const lng = Number(lngText);
      if (!Number.isFinite(lat) || !Number.isFinite(lng)) {
        setError('Vui lòng nhập vĩ độ và kinh độ hợp lệ để chèn đỉnh.');
        return false;
      }
      setError(null);
      handleInsertVertex({ lat, lng });
      return true;
    },
    [handleInsertVertex],
  );

  const handleSaveDirection = useCallback(async () => {
    if (!directionId) return;
    const session = directionSessionRef.current;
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
      if (!isMountedRef.current || directionSessionRef.current !== session) return;
      setVisits(saved.visits);
      setStationOrderBase(saved.visits.length > 0 ? saved.visits[0].stationOrder : 0);
      setIsDirty(false);
      setNotice(`Đã lưu ${saved.visits.length} trạm.`);
    } catch (err) {
      if (!isMountedRef.current || directionSessionRef.current !== session) return;
      setError(getApiErrorMessage(err, 'Không lưu được chiều tuyến.'));
    } finally {
      if (isMountedRef.current && directionSessionRef.current === session) {
        setSaving(false);
      }
    }
  }, [api, directionId, visits]);

  const clearWarningToast = useCallback(() => setWarningToast(null), []);
  const clearNotice = useCallback(() => setNotice(null), []);

  const selectedSegment = useMemo(() => {
    if (selectedSegmentIndex === null || !previousVisit || !selectedVisit) return null;
    return {
      index: selectedSegmentIndex,
      total: Math.max(0, visits.length - 1),
      previousVisit,
      visit: selectedVisit,
      vertices: selectedVertices,
    };
  }, [selectedSegmentIndex, visits.length, previousVisit, selectedVisit, selectedVertices]);

  const visitActions = useMemo(
    () => ({
      onSelectSegment: selectSegmentAndFocus,
      onMoveVisit: handleMoveVisit,
      onRemoveVisit: handleRemoveVisit,
      onAppendStop: handleAppendStop,
    }),
    [selectSegmentAndFocus, handleMoveVisit, handleRemoveVisit, handleAppendStop],
  );

  const mapActions = useMemo(
    () => ({
      onSelectSegment: selectSegmentAndFocus,
      onInsertVertex: handleInsertVertex,
      onMoveVertex: handleMoveVertex,
      onRemoveVertex: handleRemoveVertex,
    }),
    [selectSegmentAndFocus, handleInsertVertex, handleMoveVertex, handleRemoveVertex],
  );

  const segmentActions = useMemo(
    () => ({
      onToggleEditMode: () => setEditMode((prev) => !prev),
      onSelectSegment: selectSegmentAndFocus,
      onSnapSegment: () => void snapSelectedSegment(),
      onResetStraightLine: handleResetStraightLine,
      onManualAddVertex: handleManualAddVertex,
      onRemoveVertex: handleRemoveVertex,
    }),
    [
      selectSegmentAndFocus,
      snapSelectedSegment,
      handleResetStraightLine,
      handleManualAddVertex,
      handleRemoveVertex,
    ],
  );

  return {
    routes,
    loadingRoutes,
    selectedRouteId,
    activeDirection,
    directionId,
    visits,
    selectedSegmentIndex,
    selectedSegment,
    focusSignal,
    editMode,
    loadingDirection,
    isDirty,
    saving,
    snappingSegment,
    snappingAll,
    error,
    warningToast,
    notice,
    clearWarningToast,
    clearNotice,
    updateRouteSelection,
    snapAllSegments,
    saveDirection: handleSaveDirection,
    visitActions,
    mapActions,
    segmentActions,
  };
}
