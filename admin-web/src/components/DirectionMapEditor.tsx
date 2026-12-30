import { useEffect, useRef } from 'react';
import L from 'leaflet';
import type { AdminVisitDto, LatLng } from '../api/types';
import { createSafeTooltipElement } from '../utils/leafletTooltip';
import { parsePathPoints } from '../utils/pathPointsUtils';
import { HCMC_CENTER } from './StopsMap';

export interface DirectionMapEditorProps {
  directionKey: string;
  visits: AdminVisitDto[];
  selectedSegmentIndex: number | null;
  onSelectSegment: (index: number) => void;
  onInsertVertex: (vertex: LatLng) => void;
  onMoveVertex: (vertexIndex: number, nextPosition: LatLng) => void;
  onRemoveVertex: (vertexIndex: number) => void;
}

export function DirectionMapEditor({
  directionKey,
  visits,
  selectedSegmentIndex,
  onSelectSegment,
  onInsertVertex,
  onMoveVertex,
  onRemoveVertex,
}: DirectionMapEditorProps) {
  const containerRef = useRef<HTMLDivElement | null>(null);
  const mapRef = useRef<L.Map | null>(null);
  const segmentsLayerRef = useRef<L.LayerGroup | null>(null);
  const stopsLayerRef = useRef<L.LayerGroup | null>(null);
  const verticesLayerRef = useRef<L.LayerGroup | null>(null);
  const fittedDirectionRef = useRef<string | null>(null);

  const callbacksRef = useRef({
    selectedSegmentIndex,
    onSelectSegment,
    onInsertVertex,
    onMoveVertex,
    onRemoveVertex,
  });
  callbacksRef.current = {
    selectedSegmentIndex,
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
    });

    L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
      maxZoom: 19,
      attribution: '© OpenStreetMap contributors',
    }).addTo(map);

    segmentsLayerRef.current = L.layerGroup().addTo(map);
    stopsLayerRef.current = L.layerGroup().addTo(map);
    verticesLayerRef.current = L.layerGroup().addTo(map);
    mapRef.current = map;

    map.on('click', (event: L.LeafletMouseEvent) => {
      if (callbacksRef.current.selectedSegmentIndex !== null) {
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

  // Render segments & stops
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

      // Render incoming segment for index >= 1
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
        const polyline = L.polyline(latLngs, {
          color: isSelected ? '#D97706' : '#006B46',
          weight: isSelected ? 5 : 4,
          opacity: isSelected ? 1 : 0.78,
          dashArray: parsed.length < 2 ? '6 6' : undefined,
        });

        polyline.on('click', (event: L.LeafletMouseEvent) => {
          L.DomEvent.stopPropagation(event);
          if (callbacksRef.current.selectedSegmentIndex === idx) {
            callbacksRef.current.onInsertVertex({
              lat: Number(event.latlng.lat.toFixed(6)),
              lng: Number(event.latlng.lng.toFixed(6)),
            });
          } else {
            callbacksRef.current.onSelectSegment(idx);
          }
        });
        polyline.addTo(segmentsLayer);

        // Render draggable vertex markers on selected segment
        if (isSelected) {
          const vertices = parsed.length >= 2 ? parsed : [
            { lat: visits[idx - 1].lat, lng: visits[idx - 1].lng },
            { lat: visit.lat, lng: visit.lng },
          ];
          vertices.forEach((vertex, vIdx) => {
            const marker = L.marker([vertex.lat, vertex.lng], {
              draggable: true,
              icon: L.divIcon({
                className: '',
                html: `<div class="tg-vertex-pin" title="Đỉnh #${vIdx + 1} (nhấp để xoá, kéo để di chuyển)"></div>`,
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

            marker.on('click', (event: L.LeafletMouseEvent) => {
              L.DomEvent.stopPropagation(event);
              callbacksRef.current.onRemoveVertex(vIdx);
            });

            marker.addTo(verticesLayer);
          });
        }
      }

      // Render numbered stop pin
      const isHighlightStop =
        selectedSegmentIndex !== null &&
        (idx === selectedSegmentIndex || idx === selectedSegmentIndex - 1);

      const stopMarker = L.marker([visit.lat, visit.lng], {
        icon: L.divIcon({
          className: '',
          html: `<div class="tg-stop-pin" style="width:24px;height:24px;background:${
            isHighlightStop ? '#D97706' : '#006B46'
          };color:#fff;">${idx + 1}</div>`,
          iconSize: [24, 24],
          iconAnchor: [12, 12],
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
      map.fitBounds(bounds, { padding: [32, 32], maxZoom: 15 });
    }
  }, [directionKey, visits, selectedSegmentIndex]);

  return (
    <div className="relative h-full min-h-[460px] w-full overflow-hidden rounded-2xl border border-slate-200 bg-slate-100">
      <div
        ref={containerRef}
        data-testid="direction-leaflet-map"
        className={`h-full min-h-[460px] w-full ${
          selectedSegmentIndex !== null ? 'cursor-crosshair' : ''
        }`}
      />
      {selectedSegmentIndex !== null && (
        <div className="pointer-events-none absolute left-3 top-3 z-[400] max-w-md rounded-xl border border-amber-300 bg-amber-50/95 px-3 py-2 text-xs font-medium text-amber-900 shadow-sm">
          Đang chỉnh đoạn #{selectedSegmentIndex}: Nhấp bản đồ để chèn đỉnh, kéo đỉnh cam để di
          chuyển, nhấp vào đỉnh cam để xoá (giữ tối thiểu 2 đỉnh).
        </div>
      )}
    </div>
  );
}
