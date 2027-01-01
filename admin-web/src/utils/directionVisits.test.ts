import { describe, expect, it } from 'vitest';
import type { AdminStopDto, AdminVisitDto } from '../api/types';
import {
  appendDirectionStop,
  buildStraightSegment,
  moveDirectionVisit,
  removeDirectionVisit,
  resolveSegmentVertices,
} from './directionVisits';

const SAMPLE_VISITS: AdminVisitDto[] = [
  {
    stationOrder: 1,
    stopId: 10,
    stopName: 'Trạm A',
    stopAddress: 'Q1',
    lat: 10.77,
    lng: 106.69,
    pathPoints: '',
    lengthMeters: 0,
  },
  {
    stationOrder: 2,
    stopId: 20,
    stopName: 'Trạm B',
    stopAddress: 'Q3',
    lat: 10.775,
    lng: 106.695,
    pathPoints: '106.69,10.77 106.692,10.773 106.695,10.775',
    lengthMeters: 780,
  },
  {
    stationOrder: 3,
    stopId: 30,
    stopName: 'Trạm C',
    stopAddress: 'Q5',
    lat: 10.78,
    lng: 106.7,
    pathPoints: '106.695,10.775 106.698,10.777 106.7,10.78',
    lengthMeters: 790,
  },
  {
    stationOrder: 4,
    stopId: 40,
    stopName: 'Trạm D',
    stopAddress: 'Q10',
    lat: 10.785,
    lng: 106.705,
    pathPoints: '106.7,10.78 106.702,10.783 106.705,10.785',
    lengthMeters: 800,
  },
];

describe('directionVisits', () => {
  it('builds a straight-line serialized segment with positive length', () => {
    const seg = buildStraightSegment(
      { lat: 10.77, lng: 106.69 },
      { lat: 10.775, lng: 106.695 },
    );
    expect(seg.pathPoints).toBe('106.69,10.77 106.695,10.775');
    expect(seg.lengthMeters).toBeGreaterThan(700);
    expect(seg.lengthMeters).toBeLessThan(900);
  });

  it('reorders a visit, rebuilds only affected segments, and keeps unaffected snapped paths', () => {
    const moved = moveDirectionVisit(SAMPLE_VISITS, 2, -1, 1);
    expect(moved.map((v) => v.stopId)).toEqual([10, 30, 20, 40]);
    expect(moved.map((v) => v.stationOrder)).toEqual([1, 2, 3, 4]);
    expect(moved[0].pathPoints).toBe('');
    expect(moved[0].lengthMeters).toBe(0);
    expect(moved[1].pathPoints).toBe('106.69,10.77 106.7,10.78');
    expect(moved[2].pathPoints).toBe('106.7,10.78 106.695,10.775');
    expect(moved[3].pathPoints).toBe('106.695,10.775 106.705,10.785');
  });

  it('removes a visit, rebuilds bridging segment, and renumbers stationOrder', () => {
    const next = removeDirectionVisit(SAMPLE_VISITS, 1, 1);
    expect(next.map((v) => v.stopId)).toEqual([10, 30, 40]);
    expect(next.map((v) => v.stationOrder)).toEqual([1, 2, 3]);
    expect(next[0].pathPoints).toBe('');
    expect(next[1].pathPoints).toBe('106.69,10.77 106.7,10.78');
    expect(next[2].pathPoints).toBe('106.7,10.78 106.702,10.783 106.705,10.785');
  });

  it('appends a stop with empty path when first and straight segment when subsequent', () => {
    const stop: AdminStopDto = {
      id: 50,
      name: 'Trạm E',
      address: 'Q11',
      lat: 10.79,
      lng: 106.71,
      searchKey: 'tram e',
      updatedAt: '2026-12-31T00:00:00.000Z',
    };

    const single = appendDirectionStop([], stop, 1);
    expect(single).toHaveLength(1);
    expect(single[0].stationOrder).toBe(1);
    expect(single[0].pathPoints).toBe('');
    expect(single[0].lengthMeters).toBe(0);

    const extended = appendDirectionStop(SAMPLE_VISITS, stop, 1);
    expect(extended).toHaveLength(5);
    expect(extended[4].stationOrder).toBe(5);
    expect(extended[4].pathPoints).toBe('106.705,10.785 106.71,10.79');
    expect(extended[4].lengthMeters).toBeGreaterThan(0);
  });

  it('resolves parsed vertices when valid and falls back to straight line otherwise', () => {
    expect(resolveSegmentVertices(SAMPLE_VISITS[0], SAMPLE_VISITS[1])).toEqual([
      { lat: 10.77, lng: 106.69 },
      { lat: 10.773, lng: 106.692 },
      { lat: 10.775, lng: 106.695 },
    ]);

    const emptyPathVisit: AdminVisitDto = {
      ...SAMPLE_VISITS[1],
      pathPoints: '',
    };
    expect(resolveSegmentVertices(SAMPLE_VISITS[0], emptyPathVisit)).toEqual([
      { lat: 10.77, lng: 106.69 },
      { lat: 10.775, lng: 106.695 },
    ]);
    expect(resolveSegmentVertices(null, null)).toEqual([]);
  });
});
