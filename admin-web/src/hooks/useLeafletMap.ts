import { useEffect, useRef } from 'react';
import L from 'leaflet';
import type { LatLng } from '../api/types';
import { useLatestRef } from './useLatestRef';

const HCMC_CENTER: [number, number] = [10.7769, 106.7009];

const OSM_TILE_URL = 'https://tile.openstreetmap.org/{z}/{x}/{y}.png';

const FALLBACK_MAP_COLORS = {
  white: '#FFFFFF',
  brand: '#0CA656',
  highlight: '#F59E0B',
  terminal: '#161D17',
} as const;

export interface MapColors {
  white: string;
  brand: string;
  highlight: string;
  terminal: string;
}

function readCssColor(token: string, fallback: string): string {
  if (typeof window === 'undefined' || typeof document === 'undefined') {
    return fallback;
  }
  const value = window
    .getComputedStyle(document.documentElement)
    .getPropertyValue(token)
    .trim();
  return value || fallback;
}

export function getMapColors(): MapColors {
  return {
    white: FALLBACK_MAP_COLORS.white,
    brand: readCssColor('--color-brand', FALLBACK_MAP_COLORS.brand),
    highlight: readCssColor('--color-return', FALLBACK_MAP_COLORS.highlight),
    terminal: readCssColor('--color-ink', FALLBACK_MAP_COLORS.terminal),
  };
}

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
  const optionsRef = useLatestRef(options);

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
