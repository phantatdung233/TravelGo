import { computePolylineLengthMeters, formatPathPoints } from "../domain/text.js";
import type { LatLng, RoutingSnapResponseDto } from "../domain/types.js";
import { BadRequestError } from "../errors.js";

export interface RoadRoutingClient {
  route(points: readonly LatLng[]): Promise<LatLng[]>;
}

/**
 * Decodes a Google/Valhalla encoded polyline string.
 * Valhalla defaults to precision 6 (factor 1e6).
 */
export function decodePolyline(encoded: string, precision = 6): LatLng[] {
  const factor = 10 ** precision;
  const coordinates: LatLng[] = [];
  let index = 0;
  let lat = 0;
  let lng = 0;

  while (index < encoded.length) {
    let result = 0;
    let shift = 0;
    let byte: number;
    do {
      byte = encoded.charCodeAt(index++) - 63;
      result |= (byte & 0x1f) << shift;
      shift += 5;
    } while (byte >= 0x20 && index < encoded.length);
    const deltaLat = (result & 1) !== 0 ? ~(result >> 1) : result >> 1;
    lat += deltaLat;

    result = 0;
    shift = 0;
    do {
      byte = encoded.charCodeAt(index++) - 63;
      result |= (byte & 0x1f) << shift;
      shift += 5;
    } while (byte >= 0x20 && index < encoded.length);
    const deltaLng = (result & 1) !== 0 ? ~(result >> 1) : result >> 1;
    lng += deltaLng;

    coordinates.push({
      lat: lat / factor,
      lng: lng / factor,
    });
  }

  return coordinates;
}

interface ValhallaResponse {
  trip?: {
    legs?: Array<{
      shape?: string;
    }>;
  };
}

export const VALHALLA_USER_AGENT =
  "TravelGo-Admin/1.0 (Backend; github.com/phantatdung233/TravelGo)";

export class ValhallaRoadRoutingClient implements RoadRoutingClient {
  constructor(
    private readonly endpointUrl: string,
    private readonly timeoutMs: number = 8000,
    private readonly fetchImpl: typeof fetch = fetch,
  ) {}

  async route(points: readonly LatLng[]): Promise<LatLng[]> {
    const payload = {
      locations: points.map((pt) => ({
        lat: pt.lat,
        lon: pt.lng,
        type: "break",
      })),
      costing: "bus",
      directions_options: { units: "kilometers" },
    };

    const response = await this.fetchImpl(this.endpointUrl, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        Accept: "application/json",
        "User-Agent": VALHALLA_USER_AGENT,
      },
      body: JSON.stringify(payload),
      signal: AbortSignal.timeout(this.timeoutMs),
    });

    if (!response.ok) {
      throw new Error(`Valhalla HTTP ${response.status}`);
    }

    const body = (await response.json()) as ValhallaResponse;
    const legs = body.trip?.legs;
    if (!Array.isArray(legs) || legs.length === 0) {
      throw new Error("Valhalla không trả về hình dạng tuyến đường");
    }

    const combined: LatLng[] = [];
    for (const leg of legs) {
      if (typeof leg.shape !== "string" || !leg.shape) {
        continue;
      }
      const decoded = decodePolyline(leg.shape, 6);
      for (const pt of decoded) {
        const last = combined[combined.length - 1];
        if (!last || last.lat !== pt.lat || last.lng !== pt.lng) {
          combined.push(pt);
        }
      }
    }

    if (combined.length < 2) {
      throw new Error("Đường bám đường bộ trả về ít hơn 2 điểm");
    }

    return combined;
  }
}

export class RoutingSnapService {
  constructor(private readonly client: RoadRoutingClient) {}

  async snap(points: readonly LatLng[]): Promise<RoutingSnapResponseDto> {
    if (points.length < 2) {
      throw new BadRequestError("Cần ít nhất 2 điểm tọa độ để bám đường bộ.");
    }

    try {
      const snappedPoints = await this.client.route(points);
      if (snappedPoints.length >= 2) {
        return {
          pathPoints: formatPathPoints(snappedPoints),
          points: snappedPoints,
          lengthMeters: Math.round(computePolylineLengthMeters(snappedPoints)),
          snapped: true,
          warning: null,
        };
      }
      return this.straightLineFallback(points, "Dịch vụ định tuyến trả về hình dạng rỗng");
    } catch (error) {
      const detail = error instanceof Error ? error.message : String(error);
      return this.straightLineFallback(points, detail);
    }
  }

  private straightLineFallback(
    points: readonly LatLng[],
    reason: string,
  ): RoutingSnapResponseDto {
    const copy = points.map((p) => ({ lat: p.lat, lng: p.lng }));
    return {
      pathPoints: formatPathPoints(copy),
      points: copy,
      lengthMeters: Math.round(computePolylineLengthMeters(copy)),
      snapped: false,
      warning: `Không thể bám đường bộ (${reason}); đã dùng đường thẳng thay thế.`,
    };
  }
}
