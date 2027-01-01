import type { AdminStopDto, LatLng, StopInputDto } from '../api/types';

export interface StopFormState {
  name: string;
  address: string;
  lat: string;
  lng: string;
}

export const EMPTY_STOP_FORM: StopFormState = {
  name: '',
  address: '',
  lat: '10.776900',
  lng: '106.700900',
};

export function stopToForm(stop: AdminStopDto): StopFormState {
  return {
    name: stop.name,
    address: stop.address,
    lat: String(stop.lat),
    lng: String(stop.lng),
  };
}

export function parseStopCoordinates(latText: string, lngText: string): LatLng | null {
  const latTrimmed = latText.trim();
  const lngTrimmed = lngText.trim();
  if (latTrimmed === '' || lngTrimmed === '') return null;
  const lat = Number(latTrimmed);
  const lng = Number(lngTrimmed);
  if (!Number.isFinite(lat) || !Number.isFinite(lng)) return null;
  return { lat, lng };
}

type StopValidationResult =
  | { ok: true; data: StopInputDto }
  | { ok: false; error: string };

export function validateStopForm(form: StopFormState): StopValidationResult {
  const name = form.name.trim();
  const address = form.address.trim();
  const latText = form.lat.trim();
  const lngText = form.lng.trim();

  if (!name) {
    return { ok: false, error: 'Tên trạm không được để trống.' };
  }
  if (latText === '' || lngText === '') {
    return { ok: false, error: 'Toạ độ vĩ độ / kinh độ không được để trống.' };
  }
  const coords = parseStopCoordinates(latText, lngText);
  if (!coords) {
    return { ok: false, error: 'Toạ độ không hợp lệ.' };
  }

  return {
    ok: true,
    data: {
      name,
      address,
      lat: coords.lat,
      lng: coords.lng,
    },
  };
}
