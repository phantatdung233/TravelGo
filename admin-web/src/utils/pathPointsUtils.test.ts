import { describe, expect, it } from 'vitest';
import {
  buildStraightLine,
  computePolylineMeters,
  insertVertex,
  moveVertex,
  parsePathPoints,
  removeVertex,
  serializePathPoints,
} from './pathPointsUtils';

describe('pathPointsUtils', () => {
  it('parses TravelGo lng,lat pathPoints into ordered { lat, lng } vertices', () => {
    const parsed = parsePathPoints('106.6983,10.7721   106.7012,10.7755 invalid 106.705,10.78');
    expect(parsed).toEqual([
      { lat: 10.7721, lng: 106.6983 },
      { lat: 10.7755, lng: 106.7012 },
      { lat: 10.78, lng: 106.705 },
    ]);
    expect(parsePathPoints('   ')).toEqual([]);
  });

  it('serializes vertices back to space-separated lng,lat pairs', () => {
    const serialized = serializePathPoints([
      { lat: 10.77211234, lng: 106.69839876 },
      { lat: 10.7755, lng: 106.7012 },
    ]);
    expect(serialized).toBe('106.698399,10.772112 106.7012,10.7755');
    expect(serializePathPoints([])).toBe('');
  });

  it('inserts a vertex along the nearest segment when index is omitted', () => {
    const initial = [
      { lat: 10.77, lng: 106.69 },
      { lat: 10.78, lng: 106.7 },
      { lat: 10.79, lng: 106.71 },
    ];
    // Closer to segment 0->1
    const inserted = insertVertex(initial, { lat: 10.774, lng: 106.696 });
    expect(inserted).toEqual([
      { lat: 10.77, lng: 106.69 },
      { lat: 10.774, lng: 106.696 },
      { lat: 10.78, lng: 106.7 },
      { lat: 10.79, lng: 106.71 },
    ]);
  });

  it('inserts a vertex at an explicit index cleanly', () => {
    const initial = [
      { lat: 10.77, lng: 106.69 },
      { lat: 10.78, lng: 106.7 },
    ];
    const inserted = insertVertex(initial, { lat: 10.775, lng: 106.695 }, 1);
    expect(inserted).toHaveLength(3);
    expect(inserted[1]).toEqual({ lat: 10.775, lng: 106.695 });
  });

  it('moves a vertex immutably without mutating original array', () => {
    const initial = [
      { lat: 10.77, lng: 106.69 },
      { lat: 10.78, lng: 106.7 },
    ];
    const moved = moveVertex(initial, 1, { lat: 10.782, lng: 106.704 });
    expect(moved[1]).toEqual({ lat: 10.782, lng: 106.704 });
    expect(initial[1]).toEqual({ lat: 10.78, lng: 106.7 });
  });

  it('removes a vertex while always preserving at least 2 vertices', () => {
    const three = [
      { lat: 10.77, lng: 106.69 },
      { lat: 10.775, lng: 106.695 },
      { lat: 10.78, lng: 106.7 },
    ];
    const two = removeVertex(three, 1);
    expect(two).toEqual([
      { lat: 10.77, lng: 106.69 },
      { lat: 10.78, lng: 106.7 },
    ]);

    // Removing again must keep 2 vertices intact
    const stillTwo = removeVertex(two, 0);
    expect(stillTwo).toEqual(two);
  });

  it('builds straight line and estimates positive distance in meters', () => {
    const line = buildStraightLine(
      { lat: 10.7721, lng: 106.6983 },
      { lat: 10.7769, lng: 106.7009 },
    );
    expect(line).toHaveLength(2);
    const meters = computePolylineMeters(line);
    expect(meters).toBeGreaterThan(500);
    expect(meters).toBeLessThan(700);
  });
});
