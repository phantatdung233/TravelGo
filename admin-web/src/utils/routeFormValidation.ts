import type { AdminRouteDto, RouteInputDto, RouteStatus } from '../api/types';
import { hhmmToMinutes, minutesToHHmm } from './formatters';

export interface RouteFormState {
  routeNo: string;
  name: string;
  type: string;
  operator: string;
  fareVnd: string;
  headwayMin: string;
  headwayMax: string;
  startTime: string;
  endTime: string;
  timeOfTrip: string;
  totalTrip: string;
  timetableIn: string;
  timetableOut: string;
  status: RouteStatus;
}

type RouteValidationResult =
  | { ok: true; data: RouteInputDto }
  | { ok: false; error: string };

const DEFAULT_ROUTE_TYPE = 'Phổ thông - Có trợ giá';

export function buildRouteFormState(route: AdminRouteDto | null): RouteFormState {
  if (!route) {
    return {
      routeNo: '',
      name: '',
      type: DEFAULT_ROUTE_TYPE,
      operator: '',
      fareVnd: '5000',
      headwayMin: '10',
      headwayMax: '15',
      startTime: '05:00',
      endTime: '20:30',
      timeOfTrip: '45',
      totalTrip: '100',
      timetableIn: '05:00 - 20:30',
      timetableOut: '05:00 - 20:30',
      status: 'DRAFT',
    };
  }

  return {
    routeNo: route.routeNo,
    name: route.name,
    type: route.type,
    operator: route.operator,
    fareVnd: String(route.fareVnd),
    headwayMin: String(route.headwayMin),
    headwayMax: String(route.headwayMax),
    startTime: minutesToHHmm(route.startMinutes),
    endTime: minutesToHHmm(route.endMinutes),
    timeOfTrip: route.timeOfTrip,
    totalTrip: route.totalTrip,
    timetableIn: route.timetableIn,
    timetableOut: route.timetableOut,
    status: route.status,
  };
}

function parseNumericField(raw: string, requiredWhenPublished: boolean): number {
  const trimmed = raw.trim();
  if (trimmed === '') {
    return requiredWhenPublished ? Number.NaN : 0;
  }
  return Number(trimmed);
}

export function validateRouteForm(form: RouteFormState): RouteValidationResult {
  const routeNo = form.routeNo.trim();
  const name = form.name.trim();
  const type = form.type.trim();
  const operator = form.operator.trim();
  const isPublished = form.status === 'PUBLISHED';

  const fareVnd = parseNumericField(form.fareVnd, isPublished);
  const headwayMin = parseNumericField(form.headwayMin, isPublished);
  const headwayMax = parseNumericField(form.headwayMax, isPublished);
  const startMinutes = hhmmToMinutes(form.startTime);
  const endMinutes = hhmmToMinutes(form.endTime);
  const timeOfTrip = form.timeOfTrip.trim();

  if (!routeNo || !name) {
    return { ok: false, error: 'Nhập số hiệu và tên tuyến.' };
  }

  if (isPublished) {
    if (!operator) {
      return { ok: false, error: 'Nhập đơn vị vận hành khi phát hành.' };
    }
    if (!Number.isInteger(fareVnd) || fareVnd <= 0) {
      return { ok: false, error: 'Giá vé phải > 0 khi phát hành.' };
    }
    if (
      !Number.isInteger(headwayMin) ||
      !Number.isInteger(headwayMax) ||
      headwayMin <= 0 ||
      headwayMax < headwayMin
    ) {
      return { ok: false, error: 'Giãn cách không hợp lệ.' };
    }
    if (endMinutes <= startMinutes) {
      return { ok: false, error: 'Giờ kết thúc phải sau giờ bắt đầu.' };
    }
    if (!/^\d+(?:\s*-\s*\d+)?$/.test(timeOfTrip)) {
      return { ok: false, error: 'Thời gian chuyến không hợp lệ (35 hoặc 40-50).' };
    }
  } else {
    if (!Number.isInteger(fareVnd) || fareVnd < 0) {
      return { ok: false, error: 'Giá vé phải >= 0.' };
    }
    if (
      !Number.isInteger(headwayMin) ||
      !Number.isInteger(headwayMax) ||
      headwayMin < 0 ||
      headwayMax < headwayMin
    ) {
      return { ok: false, error: 'Giãn cách không hợp lệ.' };
    }
    if (startMinutes < 0 || startMinutes > 1440 || endMinutes < 0 || endMinutes > 1440) {
      return { ok: false, error: 'Giờ hoạt động không hợp lệ.' };
    }
  }

  return {
    ok: true,
    data: {
      routeNo,
      name,
      type: type || DEFAULT_ROUTE_TYPE,
      operator,
      fareVnd,
      headwayMin,
      headwayMax,
      startMinutes,
      endMinutes,
      timeOfTrip,
      totalTrip: form.totalTrip.trim(),
      timetableIn: form.timetableIn.trim(),
      timetableOut: form.timetableOut.trim(),
      status: form.status,
    },
  };
}
