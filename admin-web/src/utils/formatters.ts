import type { RouteStatus } from '../api/types';

export function minutesToHHmm(minutes: number): string {
  const safe = Number.isFinite(minutes) ? Math.max(0, Math.min(24 * 60 - 1, Math.round(minutes))) : 0;
  const hours = Math.floor(safe / 60);
  const mins = safe % 60;
  return `${String(hours).padStart(2, '0')}:${String(mins).padStart(2, '0')}`;
}

export function hhmmToMinutes(value: string): number {
  const match = /^(\d{1,2}):(\d{2})$/.exec(value.trim());
  if (!match) return 0;
  const hours = Number(match[1]);
  const mins = Number(match[2]);
  if (!Number.isFinite(hours) || !Number.isFinite(mins)) return 0;
  return Math.max(0, Math.min(24 * 60 - 1, hours * 60 + mins));
}

export function formatVnd(amount: number): string {
  return `${new Intl.NumberFormat('vi-VN').format(amount)} ₫`;
}

export function formatDistance(meters: number): string {
  if (!Number.isFinite(meters) || meters <= 0) return '0 m';
  if (meters >= 1000) {
    return `${(meters / 1000).toFixed(2)} km`;
  }
  return `${Math.round(meters)} m`;
}

export function formatBytes(bytes: number): string {
  if (!Number.isFinite(bytes) || bytes < 0) return '0 B';
  if (bytes < 1024) return `${bytes} B`;
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`;
  return `${(bytes / (1024 * 1024)).toFixed(2)} MB`;
}

export function formatDateTime(iso: string): string {
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) return iso;
  return new Intl.DateTimeFormat('vi-VN', {
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
  }).format(date);
}

export function shortSha256(sha256: string, length = 12): string {
  return sha256 ? sha256.slice(0, length) : '—';
}

export function routeStatusLabel(status: RouteStatus): string {
  switch (status) {
    case 'PUBLISHED':
      return 'Đang phát hành';
    case 'DRAFT':
      return 'Bản nháp';
    case 'ARCHIVED':
      return 'Lưu trữ';
  }
}

export function directionLabel(direction: 0 | 1): string {
  return direction === 0 ? 'Chiều đi' : 'Chiều về';
}
