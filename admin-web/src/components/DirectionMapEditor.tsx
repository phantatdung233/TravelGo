import { useEffect, useRef, type ReactNode } from 'react';
import L from 'leaflet';
import { Maximize2 } from 'lucide-react';
import type { AdminVisitDto, LatLng } from '../api/types';
import { createSafeTooltipElement } from '../utils/leafletTooltip';
import { parsePathPoints } from '../utils/pathPointsUtils';
import { HCMC_CENTER } from './StopsMap';

export interface DirectionMapEditorProps {
  directionKey: string;
  visits: AdminVisitDto[];
  selectedSegmentIndex: number | null;
  editMode: boolean;
  focusSignal: number;
  onSelectSegment: (index: number) => void;
  onInsertVertex: (vertex: LatLng) => void;
  onMoveVertex: (vertexIndex: number, nextPosition: LatLng) => void;
  onRemoveVertex: (vertexIndex: number) => void;
  bottomOverlay?: ReactNode;
}

export function DirectionMapEditor({
  directionKey,
  visits,
  selectedSegmentIndex,
  editMode,
  focusSignal,
  onSelectSegment,
  onInsertVertex,
  onMoveVertex,
  onRemoveVertex,
  bottomOverlay,
}: DirectionMapEditorProps) {
  const containerRef = useRef<HTMLDivElement | null>(null);
  const mapRef = useRef<L.Map | null>(null);
  const segmentsLayerRef = useRef<L.LayerGroup | null>(null);
  const stopsLayerRef = useRef<L.LayerGroup | null>(null);
  const verticesLayerRef = useRef<L.LayerGroup | null>(null);
  const fittedDirectionRef = useRef<string | null>(null);
  const lastFocusSignalRef = useRef<number>(focusSignal);

  const callbacksRef = useRef({
    selectedSegmentIndex,
    editMode,
    onSelectSegment,
    onInsertVertex,
    onMoveVertex,
    onRemoveVertex,
  });
  callbacksRef.current = {
    selectedSegmentIndex,
    editMode,
    onSelectSegment,
    onInsertVertex,
    onMoveVertex,
    onRemoveVertex,
  };

  useEffect(() => {
    const container = containerRef.current;
    if (!container) return;

    const map = L.map(container, {
      center: HCMC_CENTER,
      zoom: 13,
      zoomControl: true,
      attributionControl: false,
      preferCanvas: true,
    });

    L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
      maxZoom: 19,
    }).addTo(map);

    segmentsLayerRef.current = L.layerGroup().addTo(map);
    stopsLayerRef.current = L.layerGroup().addTo(map);
    verticesLayerRef.current = L.layerGroup().addTo(map);
    mapRef.current = map;

    map.on('click', (event: L.LeafletMouseEvent) => {
      if (
        callbacksRef.current.editMode &&
        callbacksRef.current.selectedSegmentIndex !== null
      ) {
        callbacksRef.current.onInsertVertex({
          lat: Number(event.latlng.lat.toFixed(6)),
          lng: Number(event.latlng.lng.toFixed(6)),
        });
      }
    });

    return () => {
      segmentsLayerRef.current = null;
      stopsLayerRef.current = null;
      verticesLayerRef.current = null;
      mapRef.current = null;
      fittedDirectionRef.current = null;
      map.remove();
    };
  }, []);

  // Render segments, stops & vertices (only when editMode is ON)
  useEffect(() => {
    const map = mapRef.current;
    const segmentsLayer = segmentsLayerRef.current;
    const stopsLayer = stopsLayerRef.current;
    const verticesLayer = verticesLayerRef.current;
    if (!map || !segmentsLayer || !stopsLayer || !verticesLayer) return;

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

        // Viền trắng nhẹ dưới tuyến giúp nổi bật trên nền bản đồ đường phố
        L.polyline(latLngs, {
          color: '#FFFFFF',
          weight: isSelected ? 9 : 7,
          opacity: isSelected ? 0.95 : 0.72,
          interactive: false,
        }).addTo(segmentsLayer);

        const polyline = L.polyline(latLngs, {
          color: isSelected ? '#F59E0B' : '#0CA656',
          weight: isSelected ? 6 : 4,
          opacity: isSelected ? 1 : 0.88,
          dashArray: parsed.length < 2 ? '7 7' : undefined,
        });

        polyline.on('click', (event: L.LeafletMouseEvent) => {
          L.DomEvent.stopPropagation(event);
          if (
            callbacksRef.current.editMode &&
            callbacksRef.current.selectedSegmentIndex === idx
          ) {
            callbacksRef.current.onInsertVertex({
              lat: Number(event.latlng.lat.toFixed(6)),
              lng: Number(event.latlng.lng.toFixed(6)),
            });
          } else {
            callbacksRef.current.onSelectSegment(idx);
          }
        });
        polyline.addTo(segmentsLayer);

        // Chỉ hiển thị các đỉnh kéo thả khi người dùng bật chế độ Chỉnh tay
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
              draggable: true,
              icon: L.divIcon({
                className: '',
                html: `<div class="tg-vertex-pin" title="Đỉnh #${vIdx + 1} (kéo di chuyển · chuột phải để xoá)"></div>`,
                iconSize: [14, 14],
                iconAnchor: [7, 7],
              }),
            });

            marker.on('dragend', () => {
              const pos = marker.getLatLng();
              callbacksRef.current.onMoveVertex(vIdx, {
                lat: Number(pos.lat.toFixed(6)),
                lng: Number(pos.lng.toFixed(6)),
              });
            });

            marker.on('contextmenu', (event: L.LeafletMouseEvent) => {
              L.DomEvent.stopPropagation(event);
              callbacksRef.current.onRemoveVertex(vIdx);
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
      const pinBg = isHighlightStop ? '#F59E0B' : isLast ? '#161D17' : '#0CA656';

      const stopMarker = L.marker([visit.lat, visit.lng], {
        icon: L.divIcon({
          className: '',
          html: `<div class="tg-stop-pin" style="width:${pinSize}px;height:${pinSize}px;font-size:${
            isHighlightStop ? 11 : 10
          }px;background:${pinBg};color:#fff;">${idx + 1}</div>`,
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
        if (idx >= 1) {
          callbacksRef.current.onSelectSegment(idx);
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
  }, [directionKey, visits, selectedSegmentIndex, editMode]);

  // Tự động căn bản đồ vào đoạn đang chọn khi người dùng bấm chọn trạm hoặc chuyển đoạn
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
  }, [focusSignal, selectedSegmentIndex, visits]);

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
    <div className="relative h-full min-h-[520px] w-full overflow-hidden rounded-2xl border border-[#BCCABC] bg-[#EEF6EB]">
      <div
        ref={containerRef}
        data-testid="direction-leaflet-map"
        className={`h-full min-h-[520px] w-full ${
          editMode && selectedSegmentIndex !== null ? 'cursor-crosshair' : ''
        }`}
      />

      {editMode && selectedSegmentIndex !== null && (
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
          className="absolute right-3 top-3 z-[400] inline-flex items-center gap-1.5 rounded-full border border-[#BCCABC] bg-white/95 px-3 py-1.5 text-xs font-semibold text-[#161D17] shadow-sm transition hover:border-[#0CA656] hover:text-[#0CA656]"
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
