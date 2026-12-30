import type { LatLng } from '../api/types';

function roundCoord(value: number): number {
  return Number(value.toFixed(6));
}

/**
 * Parses TravelGo pathPoints format ("lng1,lat1 lng2,lat2 ...") into ordered { lat, lng } vertices.
 * Note: TravelGo contract stores longitude FIRST, latitude SECOND.
 */
export function parsePathPoints(pathPoints: string): LatLng[] {
  const trimmed = pathPoints.trim();
  if (!trimmed) return [];

  const vertices: LatLng[] = [];
  for (const token of trimmed.split(/\s+/)) {
    const parts = token.split(',');
    if (parts.length !== 2) continue;
    const lng = Number(parts[0]);
    const lat = Number(parts[1]);
    if (!Number.isFinite(lat) || !Number.isFinite(lng)) continue;
    vertices.push({ lat, lng });
  }
  return vertices;
}

/**
 * Serializes { lat, lng } vertices back to TravelGo pathPoints format ("lng1,lat1 lng2,lat2 ...").
 */
export function serializePathPoints(points: LatLng[]): string {
  if (points.length === 0) return '';
  return points
    .map((pt) => `${roundCoord(pt.lng)},${roundCoord(pt.lat)}`)
    .join(' ');
}

function squaredDistanceToSegment(p: LatLng, a: LatLng, b: LatLng): number {
  const dx = b.lng - a.lng;
  const dy = b.lat - a.lat;
  const lenSq = dx * dx + dy * dy;
  if (lenSq === 0) {
    const px = p.lng - a.lng;
    const py = p.lat - a.lat;
    return px * px + py * py;
  }
  const t = Math.max(0, Math.min(1, ((p.lng - a.lng) * dx + (p.lat - a.lat) * dy) / lenSq));
  const projLng = a.lng + t * dx;
  const projLat = a.lat + t * dy;
  const px = p.lng - projLng;
  const py = p.lat - projLat;
  return px * px + py * py;
}

/**
 * Inserts a new vertex into the polyline.
 * If `index` is provided, inserts at clamped index [0..points.length].
 * If `index` is omitted and there are >= 2 vertices, inserts along the nearest sub-segment
 * between consecutive vertices (preserving start & end ordering).
 */
export function insertVertex(points: LatLng[], vertex: LatLng, index?: number): LatLng[] {
  const normalized: LatLng = {
    lat: roundCoord(vertex.lat),
    lng: roundCoord(vertex.lng),
  };

  if (index !== undefined) {
    const clamped = Math.max(0, Math.min(points.length, index));
    return [...points.slice(0, clamped), normalized, ...points.slice(clamped)];
  }

  if (points.length < 2) {
    return [...points, normalized];
  }

  let bestInsertIndex = points.length - 1;
  let bestDistSq = Number.POSITIVE_INFINITY;
  for (let i = 0; i < points.length - 1; i += 1) {
    const distSq = squaredDistanceToSegment(normalized, points[i], points[i + 1]);
    if (distSq < bestDistSq) {
      bestDistSq = distSq;
      bestInsertIndex = i + 1;
    }
  }

  return [
    ...points.slice(0, bestInsertIndex),
    normalized,
    ...points.slice(bestInsertIndex),
  ];
}

/**
 * Moves the vertex at `index` to `nextPosition`, returning a new array.
 */
export function moveVertex(
  points: LatLng[],
  index: number,
  nextPosition: LatLng,
): LatLng[] {
  if (index < 0 || index >= points.length) {
    return points;
  }
  const normalized: LatLng = {
    lat: roundCoord(nextPosition.lat),
    lng: roundCoord(nextPosition.lng),
  };
  return points.map((pt, i) => (i === index ? normalized : pt));
}

/**
 * Removes the vertex at `index`, preserving TravelGo's invariant of at least 2 vertices per segment.
 */
export function removeVertex(points: LatLng[], index: number): LatLng[] {
  if (points.length <= 2) {
    return points;
  }
  if (index < 0 || index >= points.length) {
    return points;
  }
  return [...points.slice(0, index), ...points.slice(index + 1)];
}

/**
 * Builds a minimal 2-point straight-line segment between two stops.
 */
export function buildStraightLine(from: LatLng, to: LatLng): LatLng[] {
  return [
    { lat: roundCoord(from.lat), lng: roundCoord(from.lng) },
    { lat: roundCoord(to.lat), lng: roundCoord(to.lng) },
  ];
}

/**
 * Computes approximate polyline length in meters using Haversine formula.
 */
export function computePolylineMeters(points: LatLng[]): number {
  if (points.length < 2) return 0;
  const earthRadiusMeters = 6371000;
  const toRad = (deg: number) => (deg * Math.PI) / 180;

  let total = 0;
  for (let i = 1; i < points.length; i += 1) {
    const a = points[i - 1];
    const b = points[i];
    const dLat = toRad(b.lat - a.lat);
    const dLng = toRad(b.lng - a.lng);
    const sinLat = Math.sin(dLat / 2);
    const sinLng = Math.sin(dLng / 2);
    const h =
      sinLat * sinLat +
      Math.cos(toRad(a.lat)) * Math.cos(toRad(b.lat)) * sinLng * sinLng;
    total += 2 * earthRadiusMeters * Math.asin(Math.min(1, Math.sqrt(h)));
  }
  return Math.round(total);
}
