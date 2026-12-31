import { useEffect, useRef } from 'react';
import L from 'leaflet';
import type { AdminStopDto, LatLng } from '../api/types';
import { useLatestRef } from '../hooks/useLatestRef';
import { getMapColors, roundMapCoord, useLeafletMap } from '../hooks/useLeafletMap';
import { createSafeTooltipElement } from '../utils/leafletTooltip';

interface StopsMapProps {
  stops: AdminStopDto[];
  selectedStopId: number | null;
  draftPosition: LatLng | null;
  isAddMode: boolean;
  onSelectStop: (stop: AdminStopDto) => void;
  onPositionChange: (position: LatLng) => void;
}

const LAYER_NAMES = ['background'] as const;

export function StopsMap({
  stops,
  selectedStopId,
  draftPosition,
  isAddMode,
  onSelectStop,
  onPositionChange,
}: StopsMapProps) {
  const activeMarkerRef = useRef<L.Marker | null>(null);
  const lastPannedStopRef = useRef<number | null>(null);

  const callbacksRef = useLatestRef({
    isAddMode,
    onSelectStop,
    onPositionChange,
  });

  const { containerRef, mapRef, layersRef } = useLeafletMap(LAYER_NAMES, {
    onMapClick: (position) => {
      if (callbacksRef.current.isAddMode) {
        callbacksRef.current.onPositionChange(position);
      }
    },
    onCleanup: () => {
      activeMarkerRef.current = null;
      lastPannedStopRef.current = null;
    },
  });

  useEffect(() => {
    const layer = layersRef.current.background;
    if (!layer) return;
    layer.clearLayers();

    const mapColors = getMapColors();

    for (const stop of stops) {
      if (stop.id === selectedStopId) continue;
      const circle = L.circleMarker([stop.lat, stop.lng], {
        radius: 6,
        color: mapColors.white,
        weight: 2,
        fillColor: mapColors.brand,
        fillOpacity: 0.92,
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
  }, [stops, selectedStopId, layersRef, callbacksRef]);

  const draftLat = draftPosition?.lat ?? null;
  const draftLng = draftPosition?.lng ?? null;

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

    const mapColors = getMapColors();

    const icon = L.divIcon({
      className: '',
      html: `<div class="tg-stop-pin" style="width:28px;height:28px;background:${
        isAddMode ? mapColors.highlight : mapColors.brand
      };color:${mapColors.white};">${isAddMode ? '+' : '●'}</div>`,
      iconSize: [28, 28],
      iconAnchor: [14, 14],
    });

    const marker = L.marker([draftLat, draftLng], {
      draggable: true,
      icon,
    }).addTo(map);

    marker.on('dragend', () => {
      const pos = marker.getLatLng();
      callbacksRef.current.onPositionChange({
        lat: roundMapCoord(pos.lat),
        lng: roundMapCoord(pos.lng),
      });
    });

    activeMarkerRef.current = marker;

    if (!isAddMode && selectedStopId !== lastPannedStopRef.current) {
      lastPannedStopRef.current = selectedStopId;
      map.panTo([draftLat, draftLng], { animate: true });
    }
  }, [draftLat, draftLng, isAddMode, selectedStopId, mapRef, callbacksRef]);

  return (
    <div className="relative h-full min-h-[440px] w-full overflow-hidden rounded-2xl border border-outline bg-surface-low">
      <div
        ref={containerRef}
        data-testid="stops-leaflet-map"
        className={`h-full min-h-[440px] w-full ${isAddMode ? 'cursor-crosshair' : ''}`}
      />
      {isAddMode && (
        <div className="pointer-events-none absolute left-3 top-3 z-[400] rounded-full border border-amber-300 bg-amber-50/95 px-3.5 py-1.5 text-xs font-semibold text-amber-900 shadow-sm">
          Nhấp bản đồ để đặt vị trí
        </div>
      )}
    </div>
  );
}
