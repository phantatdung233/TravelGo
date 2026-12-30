import '@testing-library/jest-dom/vitest';
import { cleanup } from '@testing-library/react';
import { afterEach, vi } from 'vitest';

// Lightweight Leaflet mock so StopsMap & DirectionMapEditor mount cleanly in jsdom
vi.mock('leaflet', () => {
  const createEventTarget = () => {
    const handlers: Record<string, Array<(e: unknown) => void>> = {};
    return {
      on: vi.fn((event: string, fn: (e: unknown) => void) => {
        handlers[event] = handlers[event] ?? [];
        handlers[event].push(fn);
        return this;
      }),
      off: vi.fn(),
      _emit: (event: string, payload: unknown) => {
        (handlers[event] ?? []).forEach((fn) => fn(payload));
      },
    };
  };

  const createLayer = () => ({
    ...createEventTarget(),
    addTo: vi.fn().mockReturnThis(),
    remove: vi.fn().mockReturnThis(),
    bindTooltip: vi.fn().mockReturnThis(),
    getLatLng: vi.fn(() => ({ lat: 10.7769, lng: 106.7009 })),
    clearLayers: vi.fn().mockReturnThis(),
  });

  const mapFactory = vi.fn(() => ({
    ...createEventTarget(),
    remove: vi.fn(),
    panTo: vi.fn(),
    fitBounds: vi.fn(),
    setView: vi.fn(),
  }));

  const L = {
    map: mapFactory,
    tileLayer: vi.fn(() => createLayer()),
    layerGroup: vi.fn(() => createLayer()),
    circleMarker: vi.fn(() => createLayer()),
    marker: vi.fn(() => createLayer()),
    polyline: vi.fn(() => createLayer()),
    divIcon: vi.fn((opts: unknown) => opts),
    latLngBounds: vi.fn((coords: unknown) => coords),
    DomEvent: {
      stopPropagation: vi.fn(),
    },
  };

  return { default: L, ...L };
});

afterEach(() => {
  cleanup();
});
