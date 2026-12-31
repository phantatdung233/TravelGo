import type { AdminStopDto, AdminVisitDto, LatLng } from '../api/types';
import {
  buildStraightLine,
  computePolylineMeters,
  parsePathPoints,
  serializePathPoints,
} from './pathPointsUtils';

export function buildStraightSegment(
  from: LatLng,
  to: LatLng,
): { pathPoints: string; lengthMeters: number } {
  const straight = buildStraightLine(from, to);
  return {
    pathPoints: serializePathPoints(straight),
    lengthMeters: computePolylineMeters(straight),
  };
}

function normalizeVisitsOrder(
  visits: AdminVisitDto[],
  baseOrder: number,
): AdminVisitDto[] {
  return visits.map((visit, idx) => {
    const stationOrder = baseOrder + idx;
    if (idx === 0) {
      return {
        ...visit,
        stationOrder,
        pathPoints: '',
        lengthMeters: 0,
      };
    }
    const existing = parsePathPoints(visit.pathPoints);
    if (existing.length < 2) {
      return {
        ...visit,
        stationOrder,
        ...buildStraightSegment(visits[idx - 1], visit),
      };
    }
    return {
      ...visit,
      stationOrder,
    };
  });
}

export function moveDirectionVisit(
  visits: AdminVisitDto[],
  index: number,
  delta: -1 | 1,
  baseOrder: number,
): AdminVisitDto[] {
  const target = index + delta;
  if (target < 0 || target >= visits.length) return visits;

  const next = [...visits];
  const [moved] = next.splice(index, 1);
  next.splice(target, 0, moved);

  const affected = new Set([index, index + 1, target, target + 1]);
  return next.map((visit, idx) => {
    const stationOrder = baseOrder + idx;
    if (idx === 0) {
      return { ...visit, stationOrder, pathPoints: '', lengthMeters: 0 };
    }
    if (affected.has(idx)) {
      return {
        ...visit,
        stationOrder,
        ...buildStraightSegment(next[idx - 1], visit),
      };
    }
    return { ...visit, stationOrder };
  });
}

export function removeDirectionVisit(
  visits: AdminVisitDto[],
  index: number,
  baseOrder: number,
): AdminVisitDto[] {
  const next = visits.filter((_, idx) => idx !== index);
  const patched = next.map((visit, idx) => {
    if (idx === index && idx >= 1) {
      return {
        ...visit,
        ...buildStraightSegment(next[idx - 1], visit),
      };
    }
    return visit;
  });
  return normalizeVisitsOrder(patched, baseOrder);
}

export function appendDirectionStop(
  visits: AdminVisitDto[],
  stop: AdminStopDto,
  baseOrder: number,
): AdminVisitDto[] {
  const prevStop = visits[visits.length - 1];
  const segment = prevStop
    ? buildStraightSegment(prevStop, stop)
    : { pathPoints: '', lengthMeters: 0 };

  const nextVisit: AdminVisitDto = {
    stationOrder: baseOrder + visits.length,
    stopId: stop.id,
    stopName: stop.name,
    stopAddress: stop.address,
    lat: stop.lat,
    lng: stop.lng,
    ...segment,
  };

  return [...visits, nextVisit];
}

export function resolveSegmentVertices(
  previousVisit: AdminVisitDto | null,
  selectedVisit: AdminVisitDto | null,
): LatLng[] {
  if (!selectedVisit) return [];
  const parsed = parsePathPoints(selectedVisit.pathPoints);
  if (parsed.length >= 2) return parsed;
  if (previousVisit) {
    return buildStraightLine(previousVisit, selectedVisit);
  }
  return [];
}
