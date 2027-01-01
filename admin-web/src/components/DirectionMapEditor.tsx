import { useEffect, useRef, type ReactNode } from 'react';
import L from 'leaflet';
import { Maximize2 } from 'lucide-react';
import type { AdminVisitDto, LatLng } from '../api/types';
import { useLatestRef } from '../hooks/useLatestRef';
import { getMapColors, roundMapCoord, useLeafletMap } from '../hooks/useLeafletMap';
import { createSafeTooltipElement } from '../utils/leafletTooltip';
import { parsePathPoints } from '../utils/pathPointsUtils';

interface DirectionMapActions {
  onSelectSegment: (index: number) => void;
  onInsertVertex: (vertex: LatLng) => void;
  onMoveVertex: (vertexIndex: number, nextPosition: LatLng) => void;
  onRemoveVertex: (vertexIndex: number) => void;
}

interface DirectionMapEditorProps {
  directionKey: string;
  visits: AdminVisitDto[];
  selectedSegmentIndex: number | null;
  editMode: boolean;
  disabled: boolean;
  focusSignal: number;
  actions: DirectionMapActions;
  bottomOverlay?: ReactNode;
}

const LAYER_NAMES = ['segments', 'stops', 'vertices'] as const;

export function DirectionMapEditor({
  directionKey,
  visits,
  selectedSegmentIndex,
  editMode,
  disabled,
  focusSignal,
  actions,
  bottomOverlay,
}: DirectionMapEditorProps) {
  const fittedDirectionRef = useRef<string | null>(null);
  const lastFocusSignalRef = useRef<number>(focusSignal);

  const stateRef = useLatestRef({
    selectedSegmentIndex,
    editMode,
    disabled,
    actions,
  });

  const { containerRef, mapRef, layersRef } = useLeafletMap(LAYER_NAMES, {
    onMapClick: (position) => {
      if (
        !stateRef.current.disabled &&
        stateRef.current.editMode &&
        stateRef.current.selectedSegmentIndex !== null
      ) {
        stateRef.current.actions.onInsertVertex(position);
      }
    },
    onCleanup: () => {
      fittedDirectionRef.current = null;
    },
  });

  useEffect(() => {
    const map = mapRef.current;
    const segmentsLayer = layersRef.current.segments;
    const stopsLayer = layersRef.current.stops;
    const verticesLayer = layersRef.current.vertices;
    if (!map || !segmentsLayer || !stopsLayer || !verticesLayer) return;

    const mapColors = getMapColors();

    segmentsLayer.clearLayers();
    stopsLayer.clearLayers();
    verticesLayer.clearLayers();

    const boundsCoords: [number, number][] = [];

    visits.forEach((visit, idx) => {
      boundsCoords.push([visit.lat, visit.lng]);

      if (idx >= 1) {
        const parsed = parsePathPoints(visit.pathPoints);
        const fallbackCoords: [number, number][] = [
          [visits[idx - 1].lat, visits[idx - 1].lng],
          [visit.lat, visit.lng],
        ];
        const latLngs: [number, number][] =
          parsed.length >= 2
            ? parsed.map((p) => [p.lat, p.lng])
            : fallbackCoords;

        const isSelected = selectedSegmentIndex === idx;

        L.polyline(latLngs, {
          color: mapColors.white,
          weight: isSelected ? 9 : 7,
          opacity: isSelected ? 0.95 : 0.72,
          interactive: false,
        }).addTo(segmentsLayer);

        const polyline = L.polyline(latLngs, {
          color: isSelected ? mapColors.highlight : mapColors.brand,
          weight: isSelected ? 6 : 4,
          opacity: isSelected ? 1 : 0.88,
          dashArray: parsed.length < 2 ? '7 7' : undefined,
        });

        polyline.on('click', (event: L.LeafletMouseEvent) => {
          L.DomEvent.stopPropagation(event);
          if (stateRef.current.disabled) return;
          if (
            stateRef.current.editMode &&
            stateRef.current.selectedSegmentIndex === idx
          ) {
            stateRef.current.actions.onInsertVertex({
              lat: roundMapCoord(event.latlng.lat),
              lng: roundMapCoord(event.latlng.lng),
            });
          } else {
            stateRef.current.actions.onSelectSegment(idx);
          }
        });
        polyline.addTo(segmentsLayer);

        if (isSelected && editMode) {
          const vertices =
            parsed.length >= 2
              ? parsed
              : [
                  { lat: visits[idx - 1].lat, lng: visits[idx - 1].lng },
                  { lat: visit.lat, lng: visit.lng },
                ];
          vertices.forEach((vertex, vIdx) => {
            const marker = L.marker([vertex.lat, vertex.lng], {
              draggable: !disabled,
              icon: L.divIcon({
                className: '',
                html: `<div class="tg-vertex-pin" title="Đỉnh #${vIdx + 1} (kéo di chuyển · chuột phải để xoá)"></div>`,
                iconSize: [14, 14],
                iconAnchor: [7, 7],
              }),
            });

            marker.on('dragend', () => {
              if (stateRef.current.disabled) return;
              const pos = marker.getLatLng();
              stateRef.current.actions.onMoveVertex(vIdx, {
                lat: roundMapCoord(pos.lat),
                lng: roundMapCoord(pos.lng),
              });
            });

            marker.on('contextmenu', (event: L.LeafletMouseEvent) => {
              L.DomEvent.stopPropagation(event);
              if (stateRef.current.disabled) return;
              stateRef.current.actions.onRemoveVertex(vIdx);
            });

            marker.addTo(verticesLayer);
          });
        }
      }

      const isHighlightStop =
        selectedSegmentIndex !== null &&
        (idx === selectedSegmentIndex || idx === selectedSegmentIndex - 1);
      const isLast = idx === visits.length - 1 && visits.length > 1;
      const pinSize = isHighlightStop ? 26 : 20;
      const pinBg = isHighlightStop
        ? mapColors.highlight
        : isLast
          ? mapColors.terminal
          : mapColors.brand;

      const stopMarker = L.marker([visit.lat, visit.lng], {
        icon: L.divIcon({
          className: '',
          html: `<div class="tg-stop-pin" style="width:${pinSize}px;height:${pinSize}px;font-size:${
            isHighlightStop ? 11 : 10
          }px;background:${pinBg};color:${mapColors.white};">${idx + 1}</div>`,
          iconSize: [pinSize, pinSize],
          iconAnchor: [pinSize / 2, pinSize / 2],
        }),
      });
      stopMarker.bindTooltip(
        createSafeTooltipElement(`${idx + 1}. ${visit.stopName}`),
        { direction: 'top' },
      );
      stopMarker.on('click', (event: L.LeafletMouseEvent) => {
        L.DomEvent.stopPropagation(event);
        if (stateRef.current.disabled) return;
        if (idx >= 1) {
          stateRef.current.actions.onSelectSegment(idx);
        }
      });
      stopMarker.addTo(stopsLayer);
    });

    if (
      boundsCoords.length > 0 &&
      fittedDirectionRef.current !== directionKey
    ) {
      fittedDirectionRef.current = directionKey;
      const bounds = L.latLngBounds(boundsCoords);
      map.fitBounds(bounds, { padding: [44, 44], maxZoom: 15 });
    }
  }, [directionKey, visits, selectedSegmentIndex, editMode, disabled, mapRef, layersRef, stateRef]);

  useEffect(() => {
    if (focusSignal === lastFocusSignalRef.current) return;
    lastFocusSignalRef.current = focusSignal;
    const map = mapRef.current;
    if (!map || selectedSegmentIndex === null || selectedSegmentIndex < 1) return;

    const prev = visits[selectedSegmentIndex - 1];
    const curr = visits[selectedSegmentIndex];
    if (!prev || !curr) return;

    const parsed = parsePathPoints(curr.pathPoints);
    const coords: [number, number][] =
      parsed.length >= 2
        ? parsed.map((p) => [p.lat, p.lng])
        : [
            [prev.lat, prev.lng],
            [curr.lat, curr.lng],
          ];
    const bounds = L.latLngBounds(coords);
    map.fitBounds(bounds, {
      paddingTopLeft: [48, 48],
      paddingBottomRight: [48, 150],
      maxZoom: 17,
    });
  }, [focusSignal, selectedSegmentIndex, visits, mapRef]);

  const handleFitFullRoute = () => {
    const map = mapRef.current;
    if (!map || visits.length === 0) return;
    const bounds = L.latLngBounds(visits.map((v) => [v.lat, v.lng] as [number, number]));
    map.fitBounds(bounds, {
      paddingTopLeft: [44, 44],
      paddingBottomRight: [44, 140],
      maxZoom: 15,
    });
  };

  return (
    <div className="relative h-full min-h-[520px] w-full overflow-hidden rounded-2xl border border-outline bg-surface-low">
      <div
        ref={containerRef}
        data-testid="direction-leaflet-map"
        className={`h-full min-h-[520px] w-full ${
          editMode && !disabled && selectedSegmentIndex !== null ? 'cursor-crosshair' : ''
        }`}
      />

      {editMode && !disabled && selectedSegmentIndex !== null && (
        <div className="pointer-events-none absolute left-14 top-3 z-[400] rounded-full border border-amber-300 bg-amber-50/95 px-3.5 py-1.5 text-xs font-semibold text-amber-900 shadow-sm">
          Nhấp bản đồ thêm đỉnh · Kéo để chỉnh · Chuột phải xoá đỉnh
        </div>
      )}

      {visits.length > 0 && (
        <button
          type="button"
          onClick={handleFitFullRoute}
          title="Thu phóng toàn tuyến"
          aria-label="Thu phóng toàn tuyến"
          className="absolute right-3 top-3 z-[400] inline-flex items-center gap-1.5 rounded-full border border-outline bg-white/95 px-3 py-1.5 text-xs font-semibold text-ink shadow-sm transition hover:border-brand hover:text-brand"
        >
          <Maximize2 className="h-3.5 w-3.5" />
          <span>Toàn tuyến</span>
        </button>
      )}

      {bottomOverlay && (
        <div className="pointer-events-none absolute inset-x-3 bottom-3 z-[400] flex justify-center">
          <div className="pointer-events-auto w-full max-w-2xl">{bottomOverlay}</div>
        </div>
      )}
    </div>
  );
}
