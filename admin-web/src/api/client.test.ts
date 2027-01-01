import { afterEach, describe, expect, it, vi } from 'vitest';
import { ApiError, getApiErrorMessage, HttpAdminApiClient } from './client';

function jsonResponse(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });
}

describe('HttpAdminApiClient', () => {
  afterEach(() => {
    vi.restoreAllMocks();
  });

  it('sends credentials: include and preserves colon in direction id URL', async () => {
    const fetchSpy = vi.spyOn(globalThis, 'fetch').mockResolvedValue(
      jsonResponse({
        id: 'R1:0',
        routeId: 1,
        direction: 0,
        name: 'A → B',
        visits: [],
      }),
    );

    const client = new HttpAdminApiClient();
    const dir = await client.getDirection('R1:0');

    expect(dir.id).toBe('R1:0');
    expect(fetchSpy).toHaveBeenCalledWith(
      '/api/admin/directions/R1:0',
      expect.objectContaining({
        method: 'GET',
        credentials: 'include',
      }),
    );
  });

  it('invokes unauthorized handler on 401 from protected endpoint, but not login 401', async () => {
    const onUnauthorized = vi.fn();
    const client = new HttpAdminApiClient();
    client.setUnauthorizedHandler(onUnauthorized);

    vi.spyOn(globalThis, 'fetch').mockResolvedValueOnce(
      jsonResponse(
        { error: 'INVALID_CREDENTIALS', message: 'Mật khẩu quản trị không đúng' },
        401,
      ),
    );
    await expect(client.login('wrong')).rejects.toMatchObject({
      status: 401,
      code: 'INVALID_CREDENTIALS',
    });
    expect(onUnauthorized).not.toHaveBeenCalled();

    vi.spyOn(globalThis, 'fetch').mockResolvedValueOnce(
      jsonResponse({ error: 'UNAUTHORIZED', message: 'Chưa đăng nhập' }, 401),
    );
    await expect(client.listRoutes()).rejects.toBeInstanceOf(ApiError);
    expect(onUnauthorized).toHaveBeenCalledTimes(1);
  });

  it('preserves referencingRoutes on 409 STOP_IN_USE', async () => {
    vi.spyOn(globalThis, 'fetch').mockResolvedValueOnce(
      jsonResponse(
        {
          error: 'STOP_IN_USE',
          message: 'Trạm đang được sử dụng bởi 1 tuyến.',
          referencingRoutes: [{ routeId: 1, routeNo: '01', direction: 0 }],
        },
        409,
      ),
    );

    const client = new HttpAdminApiClient();
    await expect(client.deleteStop(35)).rejects.toMatchObject({
      status: 409,
      code: 'STOP_IN_USE',
      referencingRoutes: [{ routeId: 1, routeNo: '01', direction: 0 }],
    });
  });

  it('preserves ValidationReportDto on 422 VALIDATION_FAILED', async () => {
    const report = {
      valid: false,
      errors: [{ code: 'EMPTY_PATH', routeNo: '01', message: 'Thiếu đoạn hình dạng' }],
      warnings: [],
      counts: { routes: 1, directions: 2, stops: 2, stopVisits: 4 },
    };

    vi.spyOn(globalThis, 'fetch').mockResolvedValueOnce(
      jsonResponse({ error: 'VALIDATION_FAILED', report }, 422),
    );

    const client = new HttpAdminApiClient();
    await expect(client.publishRelease({ bump: 'patch' })).rejects.toMatchObject({
      status: 422,
      code: 'VALIDATION_FAILED',
      report,
    });
  });

  it('extracts message from ApiError and falls back for blank or non-ApiError values', () => {
    const apiErr = new ApiError({ status: 400, code: 'BAD_REQUEST', message: 'Dữ liệu sai' });
    const blankApiErr = new ApiError({ status: 500, code: 'SERVER_ERROR', message: '' });

    expect(getApiErrorMessage(apiErr, 'Lỗi mặc định')).toBe('Dữ liệu sai');
    expect(getApiErrorMessage(blankApiErr, 'Lỗi mặc định')).toBe('Lỗi mặc định');
    expect(getApiErrorMessage(new Error('raw'), 'Lỗi mặc định')).toBe('Lỗi mặc định');
    expect(getApiErrorMessage(null, 'Lỗi mặc định')).toBe('Lỗi mặc định');
  });
});
