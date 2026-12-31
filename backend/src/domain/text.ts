import type { LatLng, SemVerBump } from "./types.js";

const HCMC_BOUNDS = {
  minLat: 10.3,
  maxLat: 11.7,
  minLng: 105.8,
  maxLng: 107.6,
} as const;

const SEMVER_REGEX = /^(?:0|[1-9]\d*)\.(?:0|[1-9]\d*)\.(?:0|[1-9]\d*)$/;
export const TRIP_TIME_REGEX = /^\d+(?:\s*-\s*\d+)?$/;
export const GITHUB_REPO_REGEX = /^[A-Za-z0-9_.-]+\/[A-Za-z0-9_.-]+$/;

const EARTH_DIAMETER_METERS = 12_742_000;

export function searchKey(value: string): string {
  return value
    .toLowerCase()
    .replace(/đ/g, "d")
    .normalize("NFD")
    .replace(/\p{Mn}+/gu, "")
    .trim()
    .replace(/\s+/g, " ");
}

export function isInHcmcBounds(lat: number, lng: number): boolean {
  return (
    Number.isFinite(lat) &&
    Number.isFinite(lng) &&
    lat >= HCMC_BOUNDS.minLat &&
    lat <= HCMC_BOUNDS.maxLat &&
    lng >= HCMC_BOUNDS.minLng &&
    lng <= HCMC_BOUNDS.maxLng
  );
}

export function haversineMeters(
  lat1: number,
  lng1: number,
  lat2: number,
  lng2: number,
): number {
  const toRad = (deg: number) => (deg * Math.PI) / 180;
  const dLat = toRad(lat2 - lat1);
  const dLng = toRad(lng2 - lng1);
  const sinLat = Math.sin(dLat / 2);
  const sinLng = Math.sin(dLng / 2);
  const angle =
    sinLat * sinLat +
    Math.cos(toRad(lat1)) * Math.cos(toRad(lat2)) * sinLng * sinLng;
  return EARTH_DIAMETER_METERS * Math.asin(Math.sqrt(Math.min(1, Math.max(0, angle))));
}

export function computePolylineLengthMeters(points: readonly LatLng[]): number {
  if (points.length < 2) {
    return 0;
  }
  let total = 0;
  for (let i = 1; i < points.length; i += 1) {
    const prev = points[i - 1]!;
    const curr = points[i]!;
    total += haversineMeters(prev.lat, prev.lng, curr.lat, curr.lng);
  }
  return total;
}

interface ParsedPathPoints {
  points: LatLng[];
  valid: boolean;
  error?: string;
}

export function parsePathPoints(raw: string): ParsedPathPoints {
  const trimmed = raw.trim();
  if (!trimmed) {
    return { points: [], valid: true };
  }
  const tokens = trimmed.split(/\s+/);
  const points: LatLng[] = [];
  for (const token of tokens) {
    const parts = token.split(",");
    if (parts.length !== 2) {
      return {
        points: [],
        valid: false,
        error: `Điểm tọa độ không hợp lệ: "${token}" (cần định dạng "lng,lat")`,
      };
    }
    const lng = Number(parts[0]);
    const lat = Number(parts[1]);
    if (
      parts[0]!.trim() === "" ||
      parts[1]!.trim() === "" ||
      !Number.isFinite(lat) ||
      !Number.isFinite(lng)
    ) {
      return {
        points: [],
        valid: false,
        error: `Giá trị tọa độ không phải số hợp lệ: "${token}"`,
      };
    }
    points.push({ lat, lng });
  }
  return { points, valid: true };
}

function formatCoordinate(value: number): string {
  return Number(value.toFixed(6)).toString();
}

export function formatPathPoints(points: readonly LatLng[]): string {
  return points
    .map((point) => `${formatCoordinate(point.lng)},${formatCoordinate(point.lat)}`)
    .join(" ");
}

interface ParsedSemVer {
  major: number;
  minor: number;
  patch: number;
}

export function parseSemVer(version: string): ParsedSemVer | null {
  if (!SEMVER_REGEX.test(version)) {
    return null;
  }
  const parts = version.split(".");
  return {
    major: Number(parts[0]),
    minor: Number(parts[1]),
    patch: Number(parts[2]),
  };
}

export function compareSemVer(a: string, b: string): number {
  const pa = parseSemVer(a);
  const pb = parseSemVer(b);
  if (!pa || !pb) {
    return a.localeCompare(b);
  }
  if (pa.major !== pb.major) return pa.major - pb.major;
  if (pa.minor !== pb.minor) return pa.minor - pb.minor;
  return pa.patch - pb.patch;
}

export function bumpSemVer(version: string, bump: SemVerBump): string {
  const parsed = parseSemVer(version);
  if (!parsed) {
    throw new Error(`Invalid SemVer: ${version}`);
  }
  switch (bump) {
    case "major":
      return `${parsed.major + 1}.0.0`;
    case "minor":
      return `${parsed.major}.${parsed.minor + 1}.0`;
    case "patch":
      return `${parsed.major}.${parsed.minor}.${parsed.patch + 1}`;
  }
}

export function formatReleasedAtIsoOffset(date: Date = new Date()): string {
  const offsetMinutes = 7 * 60;
  const shifted = new Date(date.getTime() + offsetMinutes * 60_000);
  const pad = (n: number, width = 2) => String(n).padStart(width, "0");
  const year = shifted.getUTCFullYear();
  const month = pad(shifted.getUTCMonth() + 1);
  const day = pad(shifted.getUTCDate());
  const hour = pad(shifted.getUTCHours());
  const minute = pad(shifted.getUTCMinutes());
  const second = pad(shifted.getUTCSeconds());
  return `${year}-${month}-${day}T${hour}:${minute}:${second}+07:00`;
}

export function computePathPointsLengthMeters(rawPathPoints: string): number {
  const trimmed = rawPathPoints.trim();
  if (!trimmed) {
    return 0;
  }
  const parsed = parsePathPoints(trimmed);
  if (!parsed.valid || parsed.points.length < 2) {
    return 0;
  }
  return computePolylineLengthMeters(parsed.points);
}

export function formatTerminalName(
  firstStopName?: string,
  lastStopName?: string,
): string {
  if (firstStopName !== undefined && lastStopName !== undefined) {
    return `${firstStopName} → ${lastStopName}`;
  }
  return firstStopName ?? "";
}

export function isSubsidizedRoute(type: string): boolean {
  return searchKey(type).includes("co tro gia");
}

export function isVinBusRoute(operator: string): boolean {
  return searchKey(operator).includes("vinbus");
}
