import { describe, expect, it } from 'vitest';
import {
  buildRouteFormState,
  validateRouteForm,
} from './routeFormValidation';

describe('routeFormValidation', () => {
  it('allows incomplete DRAFT route with blank operator, zero headway, and blank timeOfTrip', () => {
    const draft = {
      ...buildRouteFormState(null),
      routeNo: ' 99 ',
      name: ' Tuyến nháp ',
      type: ' ',
      operator: '',
      fareVnd: '5200',
      headwayMin: '',
      headwayMax: '0',
      timeOfTrip: '',
      status: 'DRAFT' as const,
    };

    const result = validateRouteForm(draft);
    expect(result).toEqual({
      ok: true,
      data: expect.objectContaining({
        routeNo: '99',
        name: 'Tuyến nháp',
        type: 'Phổ thông - Có trợ giá',
        operator: '',
        fareVnd: 5200,
        headwayMin: 0,
        headwayMax: 0,
        timeOfTrip: '',
        status: 'DRAFT',
      }),
    });
  });

  it('rejects PUBLISHED route with missing operator, non-positive fare, invalid headway, or bad timeOfTrip', () => {
    const basePublished = {
      ...buildRouteFormState(null),
      routeNo: '01',
      name: 'Bến Thành - Chợ Lớn',
      operator: 'SaigonBus',
      status: 'PUBLISHED' as const,
    };

    expect(validateRouteForm({ ...basePublished, operator: '' })).toEqual({
      ok: false,
      error: 'Nhập đơn vị vận hành khi phát hành.',
    });
    expect(validateRouteForm({ ...basePublished, fareVnd: '0' })).toEqual({
      ok: false,
      error: 'Giá vé phải > 0 khi phát hành.',
    });
    expect(
      validateRouteForm({ ...basePublished, startTime: '20:00', endTime: '06:00' }),
    ).toEqual({
      ok: false,
      error: 'Giờ kết thúc phải sau giờ bắt đầu.',
    });
    expect(validateRouteForm({ ...basePublished, timeOfTrip: 'abc' })).toEqual({
      ok: false,
      error: 'Thời gian chuyến không hợp lệ (35 hoặc 40-50).',
    });
    expect(validateRouteForm({ ...basePublished, timeOfTrip: '40-50' })).toMatchObject({
      ok: true,
    });
  });
});
