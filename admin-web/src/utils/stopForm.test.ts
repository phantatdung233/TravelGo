import { describe, expect, it } from 'vitest';
import {
  EMPTY_STOP_FORM,
  parseStopCoordinates,
  stopToForm,
  validateStopForm,
} from './stopForm';

describe('stopForm', () => {
  it('converts AdminStopDto to form state and parses valid coordinates', () => {
    const form = stopToForm({
      id: 35,
      name: 'Bến Thành',
      address: 'Quận 1',
      lat: 10.7721,
      lng: 106.6983,
      searchKey: 'ben thanh',
      updatedAt: '2026-12-31T00:00:00.000Z',
    });

    expect(form).toEqual({
      name: 'Bến Thành',
      address: 'Quận 1',
      lat: '10.7721',
      lng: '106.6983',
    });
    expect(parseStopCoordinates(form.lat, form.lng)).toEqual({
      lat: 10.7721,
      lng: 106.6983,
    });
    expect(parseStopCoordinates('', '106.7')).toBeNull();
    expect(parseStopCoordinates('abc', '106.7')).toBeNull();
  });

  it('rejects blank name, blank coordinates, and non-numeric coordinates', () => {
    expect(validateStopForm({ ...EMPTY_STOP_FORM, name: '   ' })).toEqual({
      ok: false,
      error: 'Tên trạm không được để trống.',
    });
    expect(
      validateStopForm({ name: 'Trạm A', address: '', lat: '', lng: '106.7' }),
    ).toEqual({
      ok: false,
      error: 'Toạ độ vĩ độ / kinh độ không được để trống.',
    });
    expect(
      validateStopForm({ name: 'Trạm A', address: '', lat: 'not-a-num', lng: '106.7' }),
    ).toEqual({
      ok: false,
      error: 'Toạ độ không hợp lệ.',
    });
    expect(
      validateStopForm({
        name: ' Trạm A ',
        address: ' Quận 1 ',
        lat: ' 10.7721 ',
        lng: ' 106.6983 ',
      }),
    ).toEqual({
      ok: true,
      data: {
        name: 'Trạm A',
        address: 'Quận 1',
        lat: 10.7721,
        lng: 106.6983,
      },
    });
  });
});
