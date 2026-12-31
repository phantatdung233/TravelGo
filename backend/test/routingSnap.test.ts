import { describe, expect, it, vi } from "vitest";
import {
  decodePolyline,
  VALHALLA_USER_AGENT,
  ValhallaRoadRoutingClient,
  type RoadRoutingClient,
} from "../src/services/routingSnapService.js";
import { createTestContext } from "./helpers.js";

function encodePolyline(points: Array<{ lat: number; lng: number }>, precision = 6): string {
  const factor = 10 ** precision;
  const encodeValue = (value: number): string => {
    let v = value < 0 ? ~(value << 1) : value << 1;
    let out = "";
    while (v >= 0x20) {
      out += String.fromCharCode((0x20 | (v & 0x1f)) + 63);
      v >>= 5;
    }
    out += String.fromCharCode(v + 63);
    return out;
  };
  let prevLat = 0;
  let prevLng = 0;
  let encoded = "";
  for (const pt of points) {
    const lat = Math.round(pt.lat * factor);
    const lng = Math.round(pt.lng * factor);
    encoded += encodeValue(lat - prevLat) + encodeValue(lng - prevLng);
    prevLat = lat;
    prevLng = lng;
  }
  return encoded;
}

describe("Road auto-snap proxy", () => {
  it("returns snapped geometry from RoadRoutingClient when upstream succeeds", async () => {
    const stubClient: RoadRoutingClient = {
      route: vi.fn(async () => [
        { lat: 10.7721, lng: 106.6983 },
        { lat: 10.7715, lng: 106.697 },
        { lat: 10.7708, lng: 106.6952 },
      ]),
    };

    const ctx = await createTestContext({ roadRoutingClient: stubClient });
    try {
      const res = await ctx.app.inject({
        method: "POST",
        url: "/api/admin/routing/snap",
        headers: ctx.authHeader,
        payload: {
          points: [
            { lat: 10.7721, lng: 106.6983 },
            { lat: 10.7708, lng: 106.6952 },
          ],
        },
      });

      expect(res.statusCode).toBe(200);
      const body = res.json();
      expect(body.snapped).toBe(true);
      expect(body.warning).toBeNull();
      expect(body.points).toHaveLength(3);
      expect(body.pathPoints).toBe(
        "106.6983,10.7721 106.697,10.7715 106.6952,10.7708",
      );
      expect(body.lengthMeters).toBeGreaterThan(300);
      expect(stubClient.route).toHaveBeenCalledTimes(1);
    } finally {
      await ctx.close();
    }
  });

  it("falls back cleanly to straight line with snapped=false and warning on upstream error", async () => {
    const failingClient: RoadRoutingClient = {
      route: vi.fn(async () => {
        throw new Error("Valhalla HTTP 503");
      }),
    };

    const ctx = await createTestContext({ roadRoutingClient: failingClient });
    try {
      const res = await ctx.app.inject({
        method: "POST",
        url: "/api/admin/routing/snap",
        headers: ctx.authHeader,
        payload: {
          points: [
            { lat: 10.7721, lng: 106.6983 },
            { lat: 10.7512, lng: 106.6525 },
          ],
        },
      });

      expect(res.statusCode).toBe(200);
      const body = res.json();
      expect(body.snapped).toBe(false);
      expect(body.warning).toContain("Valhalla HTTP 503");
      expect(body.points).toEqual([
        { lat: 10.7721, lng: 106.6983 },
        { lat: 10.7512, lng: 106.6525 },
      ]);
      expect(body.pathPoints).toBe("106.6983,10.7721 106.6525,10.7512");
      expect(body.lengthMeters).toBeGreaterThan(5000);
    } finally {
      await ctx.close();
    }
  });

  it("decodes Valhalla polyline6 (precision 6) and sends costing=bus", async () => {
    const leg1 = [
      { lat: 10.7721, lng: 106.6983 },
      { lat: 10.771, lng: 106.696 },
    ];
    const leg2 = [
      { lat: 10.771, lng: 106.696 },
      { lat: 10.7695, lng: 106.6942 },
    ];
    const encoded1 = encodePolyline(leg1, 6);
    const encoded2 = encodePolyline(leg2, 6);

    expect(decodePolyline(encoded1, 6)).toEqual(leg1);

    let capturedBody: unknown;
    let capturedHeaders: unknown;
    const mockFetch: typeof fetch = vi.fn(async (_url, init) => {
      capturedBody = JSON.parse(String(init?.body));
      capturedHeaders = init?.headers;
      return new Response(
        JSON.stringify({
          trip: { legs: [{ shape: encoded1 }, { shape: encoded2 }] },
        }),
        { status: 200, headers: { "Content-Type": "application/json" } },
      );
    });

    const client = new ValhallaRoadRoutingClient(
      "https://valhalla.test/route",
      5000,
      mockFetch,
    );
    const routed = await client.route([leg1[0]!, leg2[1]!]);

    expect(capturedHeaders).toMatchObject({
      "User-Agent": VALHALLA_USER_AGENT,
    });
    expect(capturedBody).toMatchObject({
      costing: "bus",
      locations: [
        { lat: 10.7721, lon: 106.6983, type: "break" },
        { lat: 10.7695, lon: 106.6942, type: "break" },
      ],
    });
    // Adjacent boundary vertex deduplicated: 3 unique vertices.
    expect(routed).toEqual([leg1[0]!, leg1[1]!, leg2[1]!]);
  });

  it("rejects fewer than 2 or more than 25 input points with HTTP 400", async () => {
    const ctx = await createTestContext();
    try {
      const tooFew = await ctx.app.inject({
        method: "POST",
        url: "/api/admin/routing/snap",
        headers: ctx.authHeader,
        payload: { points: [{ lat: 10.7721, lng: 106.6983 }] },
      });
      expect(tooFew.statusCode).toBe(400);

      const tooManyPoints = Array.from({ length: 26 }, (_, idx) => ({
        lat: 10.77 + idx * 0.0005,
        lng: 106.69 + idx * 0.0005,
      }));
      const tooMany = await ctx.app.inject({
        method: "POST",
        url: "/api/admin/routing/snap",
        headers: ctx.authHeader,
        payload: { points: tooManyPoints },
      });
      expect(tooMany.statusCode).toBe(400);
    } finally {
      await ctx.close();
    }
  });
});
