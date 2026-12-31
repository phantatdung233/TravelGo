import { useEffect, useRef } from 'react';
import L from 'leaflet';
import type { LatLng } from '../api/types';

const HCMC_CENTER: [number, number] = [10.7769, 106.7009];

const OSM_TILE_URL = 'https://tile.openstreetmap.org/{z}/{x}/{y}.png';

export const MAP_COLORS = {
  white: '#FFFFFF',
  brand: '#0CA656',
  highlight: '#F59E0B',
  terminal: '#161D17',
} as const;

export function roundMapCoord(value: number): number {
  return Number(value.toFixed(6));
}

interface UseLeafletMapOptions {
  onMapClick?: (position: LatLng) => void;
  onCleanup?: () => void;
}

export function useLeafletMap<K extends string>(
  layerNames: readonly K[],
  options: UseLeafletMapOptions = {},
) {
  const containerRef = useRef<HTMLDivElement | null>(null);
  const mapRef = useRef<L.Map | null>(null);
  const layersRef = useRef<Partial<Record<K, L.LayerGroup>>>({});
  const initialLayerNamesRef = useRef(layerNames);
  const optionsRef = useRef(options);
  optionsRef.current = options;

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

    L.tileLayer(OSM_TILE_URL, { maxZoom: 19 }).addTo(map);

    const createdLayers: Partial<Record<K, L.LayerGroup>> = {};
    for (const name of initialLayerNamesRef.current) {
      createdLayers[name] = L.layerGroup().addTo(map);
    }
    layersRef.current = createdLayers;
    mapRef.current = map;

    map.on('click', (event: L.LeafletMouseEvent) => {
      optionsRef.current.onMapClick?.({
        lat: roundMapCoord(event.latlng.lat),
        lng: roundMapCoord(event.latlng.lng),
      });
    });

    return () => {
      layersRef.current = {};
      mapRef.current = null;
      optionsRef.current.onCleanup?.();
      map.remove();
    };
  }, []);

  return { containerRef, mapRef, layersRef };
}
