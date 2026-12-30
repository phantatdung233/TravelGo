import { useEffect, useRef } from 'react';
import L from 'leaflet';
import type { AdminStopDto, LatLng } from '../api/types';
import { createSafeTooltipElement } from '../utils/leafletTooltip';

export const HCMC_CENTER: [number, number] = [10.7769, 106.7009];

export interface StopsMapProps {
  stops: AdminStopDto[];
  selectedStopId: number | null;
  draftPosition: LatLng | null;
  isAddMode: boolean;
  onSelectStop: (stop: AdminStopDto) => void;
  onMapClick: (position: LatLng) => void;
  onDragPositionChange: (position: LatLng) => void;
}

export function StopsMap({
  stops,
  selectedStopId,
  draftPosition,
  isAddMode,
  onSelectStop,
  onMapClick,
  onDragPositionChange,
}: StopsMapProps) {
  const containerRef = useRef<HTMLDivElement | null>(null);
  const mapRef = useRef<L.Map | null>(null);
  const backgroundLayerRef = useRef<L.LayerGroup | null>(null);
  const activeMarkerRef = useRef<L.Marker | null>(null);

  const callbacksRef = useRef({
    isAddMode,
    onSelectStop,
    onMapClick,
    onDragPositionChange,
  });
  callbacksRef.current = {
    isAddMode,
    onSelectStop,
    onMapClick,
    onDragPositionChange,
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

    const backgroundLayer = L.layerGroup().addTo(map);
    backgroundLayerRef.current = backgroundLayer;
    mapRef.current = map;

    map.on('click', (event: L.LeafletMouseEvent) => {
      if (callbacksRef.current.isAddMode) {
        callbacksRef.current.onMapClick({
          lat: Number(event.latlng.lat.toFixed(6)),
          lng: Number(event.latlng.lng.toFixed(6)),
        });
      }
    });

    return () => {
      activeMarkerRef.current = null;
      backgroundLayerRef.current = null;
      mapRef.current = null;
      map.remove();
    };
  }, []);

  // Update background circle markers for non-selected stops
  useEffect(() => {
    const layer = backgroundLayerRef.current;
    if (!layer) return;
    layer.clearLayers();

    for (const stop of stops) {
      if (stop.id === selectedStopId) continue;
      const circle = L.circleMarker([stop.lat, stop.lng], {
        radius: 6,
        color: '#ffffff',
        weight: 2,
        fillColor: '#006B46',
        fillOpacity: 0.9,
      });
      circle.bindTooltip(
        createSafeTooltipElement(`${stop.name} (#${stop.id})`),
        { direction: 'top' },
      );
      circle.on('click', (event: L.LeafletMouseEvent) => {
        L.DomEvent.stopPropagation(event);
        callbacksRef.current.onSelectStop(stop);
      });
      circle.addTo(layer);
    }
  }, [stops, selectedStopId]);

  const draftLat = draftPosition?.lat ?? null;
  const draftLng = draftPosition?.lng ?? null;
  const lastPannedStopRef = useRef<number | null>(null);

  // Update draggable active marker (either selected stop or new draft stop)
  useEffect(() => {
    const map = mapRef.current;
    if (!map) return;

    if (activeMarkerRef.current) {
      activeMarkerRef.current.remove();
      activeMarkerRef.current = null;
    }

    if (draftLat === null || draftLng === null) {
      lastPannedStopRef.current = null;
      return;
    }

    const icon = L.divIcon({
      className: '',
      html: `<div class="tg-stop-pin" style="width:28px;height:28px;background:${
        isAddMode ? '#D97706' : '#006B46'
      };color:#fff;">${isAddMode ? '+' : '★'}</div>`,
      iconSize: [28, 28],
      iconAnchor: [14, 14],
    });

    const marker = L.marker([draftLat, draftLng], {
      draggable: true,
      icon,
    }).addTo(map);

    marker.on('dragend', () => {
      const pos = marker.getLatLng();
      callbacksRef.current.onDragPositionChange({
        lat: Number(pos.lat.toFixed(6)),
        lng: Number(pos.lng.toFixed(6)),
      });
    });

    activeMarkerRef.current = marker;

    if (!isAddMode && selectedStopId !== lastPannedStopRef.current) {
      lastPannedStopRef.current = selectedStopId;
      map.panTo([draftLat, draftLng], { animate: true });
    }
  }, [draftLat, draftLng, isAddMode, selectedStopId]);

  return (
    <div className="relative h-full min-h-[440px] w-full overflow-hidden rounded-2xl border border-slate-200 bg-slate-100">
      <div
        ref={containerRef}
        data-testid="stops-leaflet-map"
        className={`h-full min-h-[440px] w-full ${isAddMode ? 'cursor-crosshair' : ''}`}
      />
      {isAddMode && (
        <div className="pointer-events-none absolute left-3 top-3 z-[400] rounded-xl border border-amber-300 bg-amber-50/95 px-3 py-2 text-xs font-medium text-amber-900 shadow-sm">
          Chế độ thêm trạm: Nhấp lên bản đồ để đặt vị trí trạm mới (có thể kéo thả marker).
        </div>
      )}
    </div>
  );
}
