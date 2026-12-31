import { act, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { describe, expect, it, vi } from 'vitest';
import type { AdminDirectionDetailDto, AdminRouteDto, SnapRouteResponseDto } from '../api/types';
import { ApiProvider } from '../context/ApiContext';
import { createMockApiClient } from '../test/mockApiClient';
import { DirectionEditorPage } from './DirectionEditorPage';

function createDeferred<T>() {
  let resolve!: (value: T) => void;
  let reject!: (reason?: unknown) => void;
  const promise = new Promise<T>((res, rej) => {
    resolve = res;
    reject = rej;
  });
  return { promise, resolve, reject };
}

const SAMPLE_ROUTE: AdminRouteDto = {
  id: 1,
  routeNo: '01',
  name: 'Bến Thành - Chợ Lớn',
  type: 'Phổ thông - Có trợ giá',
  operator: 'SaigonBus',
  fareVnd: 5000,
  headwayMin: 10,
  headwayMax: 15,
  startMinutes: 300,
  endMinutes: 1230,
  timeOfTrip: '35',
  totalTrip: '120',
  timetableIn: '05:00 - 20:30',
  timetableOut: '05:00 - 20:30',
  status: 'PUBLISHED',
  updatedAt: '2026-12-31T00:00:00.000Z',
};

const SAMPLE_DIRECTION: AdminDirectionDetailDto = {
  id: 'R1:0',
  routeId: 1,
  direction: 0,
  name: 'Bến Thành → Chợ Lớn',
  visits: [
    {
      stationOrder: 1,
      stopId: 10,
      stopName: 'Bến Thành',
      stopAddress: 'Quận 1',
      lat: 10.7721,
      lng: 106.6983,
      pathPoints: '',
      lengthMeters: 0,
    },
    {
      stationOrder: 2,
      stopId: 20,
      stopName: 'Nguyễn Thị Minh Khai',
      stopAddress: 'Quận 3',
      lat: 10.776,
      lng: 106.692,
      pathPoints: '106.6983,10.7721 106.692,10.776',
      lengthMeters: 810,
    },
    {
      stationOrder: 3,
      stopId: 30,
      stopName: 'Bến xe Chợ Lớn',
      stopAddress: 'Quận 5',
      lat: 10.7518,
      lng: 106.6518,
      pathPoints: '106.692,10.776 106.6518,10.7518',
      lengthMeters: 5100,
    },
  ],
};

describe('DirectionEditorPage', () => {
  it('supports reordering visits, Auto-snap with fallback warning, manual vertex editing, and saving direction visits', async () => {
    const user = userEvent.setup();
    const api = createMockApiClient({
      listRoutes: vi.fn().mockResolvedValue({ items: [SAMPLE_ROUTE], total: 1 }),
      getDirection: vi.fn().mockResolvedValue(SAMPLE_DIRECTION),
      snapRoute: vi.fn().mockResolvedValue({
        pathPoints: '106.6983,10.7721 106.695,10.774 106.692,10.776',
        points: [
          { lat: 10.7721, lng: 106.6983 },
          { lat: 10.774, lng: 106.695 },
          { lat: 10.776, lng: 106.692 },
        ],
        lengthMeters: 845,
        snapped: false,
        warning: 'Valhalla tạm thời quá tải — đã dùng đường thẳng dự phòng.',
      }),
      updateDirectionVisits: vi.fn().mockImplementation(async (id, input) => ({
        ...SAMPLE_DIRECTION,
        id,
        visits: input.visits.map((v: { stopId: number; pathPoints: string }, idx: number) => ({
          stationOrder: idx + 1,
          stopId: v.stopId,
          stopName: `Stop ${v.stopId}`,
          stopAddress: 'TP.HCM',
          lat: 10.77,
          lng: 106.69,
          pathPoints: v.pathPoints,
          lengthMeters: idx === 0 ? 0 : 500,
        })),
      })),
    });

    render(
      <MemoryRouter initialEntries={['/directions?routeId=1&direction=0']}>
        <ApiProvider client={api}>
          <DirectionEditorPage />
        </ApiProvider>
      </MemoryRouter>,
    );

    expect(await screen.findByText('Bến Thành')).toBeInTheDocument();
    expect(screen.getByText('Nguyễn Thị Minh Khai')).toBeInTheDocument();
    expect(screen.getByText('Bến xe Chợ Lớn')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Auto-snap bám đường bộ' }));

    await waitFor(() => {
      expect(api.snapRoute).toHaveBeenCalledWith({
        points: [
          { lat: 10.7721, lng: 106.6983 },
          { lat: 10.776, lng: 106.692 },
        ],
      });
    });
    expect(
      await screen.findByText('Valhalla tạm thời quá tải — đã dùng đường thẳng dự phòng.'),
    ).toBeInTheDocument();

    expect(screen.queryByRole('button', { name: 'Chèn đỉnh' })).not.toBeInTheDocument();

    expect(screen.getByText('Đoạn #1/2')).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Đoạn tiếp' }));
    expect(screen.getByText('Đoạn #2/2')).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Đoạn trước' }));
    expect(screen.getByText('Đoạn #1/2')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Chỉnh tay' }));

    await user.click(screen.getByRole('button', { name: 'Chèn đỉnh' }));
    expect(
      await screen.findByText('Vui lòng nhập vĩ độ và kinh độ hợp lệ để chèn đỉnh.'),
    ).toBeInTheDocument();

    await user.type(screen.getByLabelText('Vĩ độ đỉnh mới'), '10.775');
    await user.type(screen.getByLabelText('Kinh độ đỉnh mới'), '106.694');
    await user.click(screen.getByRole('button', { name: 'Chèn đỉnh' }));
    expect(screen.getByText(/#3: 106\.694,10\.775/)).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Xoá đỉnh 2' }));
    expect(screen.getByText(/Chỉnh tay đỉnh polyline \(3 đỉnh\)/)).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Di chuyển lên Bến xe Chợ Lớn' }));

    await user.click(screen.getByRole('button', { name: /Lưu chiều tuyến/ }));

    await waitFor(() => {
      expect(api.updateDirectionVisits).toHaveBeenCalledWith('R1:0', {
        visits: [
          { stopId: 10, pathPoints: '' },
          expect.objectContaining({ stopId: 30 }),
          expect.objectContaining({ stopId: 20 }),
        ],
      });
    });

    await user.click(screen.getByRole('tab', { name: 'Chiều về' }));
    await waitFor(() => {
      expect(api.getDirection).toHaveBeenCalledWith('R1:1');
    });
  });

  it('filters routes in searchable route picker dropdown and switches route cleanly', async () => {
    const user = userEvent.setup();
    const secondRoute: AdminRouteDto = {
      ...SAMPLE_ROUTE,
      id: 19,
      routeNo: '19',
      name: 'Bến Thành - Đại Học Quốc Gia',
    };
    const api = createMockApiClient({
      listRoutes: vi.fn().mockResolvedValue({ items: [SAMPLE_ROUTE, secondRoute], total: 2 }),
      getDirection: vi.fn().mockResolvedValue(SAMPLE_DIRECTION),
    });

    render(
      <MemoryRouter initialEntries={['/directions?routeId=1&direction=0']}>
        <ApiProvider client={api}>
          <DirectionEditorPage />
        </ApiProvider>
      </MemoryRouter>,
    );

    expect(await screen.findByText('Bến Thành')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Chọn Tuyến' }));
    await user.type(screen.getByLabelText('Tìm nhanh tuyến'), 'quoc gia');
    expect(screen.queryByRole('option', { name: /Chợ Lớn/i })).not.toBeInTheDocument();
    await user.click(screen.getByRole('option', { name: /Đại Học Quốc Gia/i }));

    await waitFor(() => {
      expect(api.getDirection).toHaveBeenCalledWith('R19:0');
    });
  });

  it('disables concurrent editing controls and blocks switching while saving or snapping a segment', async () => {
    const user = userEvent.setup();
    const saveDeferred = createDeferred<AdminDirectionDetailDto>();
    const snapDeferred = createDeferred<SnapRouteResponseDto>();

    const api = createMockApiClient({
      listRoutes: vi.fn().mockResolvedValue({ items: [SAMPLE_ROUTE], total: 1 }),
      getDirection: vi.fn().mockResolvedValue(SAMPLE_DIRECTION),
      updateDirectionVisits: vi.fn().mockReturnValue(saveDeferred.promise),
      snapRoute: vi.fn().mockReturnValue(snapDeferred.promise),
    });

    render(
      <MemoryRouter initialEntries={['/directions?routeId=1&direction=0']}>
        <ApiProvider client={api}>
          <DirectionEditorPage />
        </ApiProvider>
      </MemoryRouter>,
    );

    expect(await screen.findByText('Bến Thành')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: /Lưu chiều tuyến/ }));

    expect(screen.getByRole('button', { name: 'Chọn Tuyến' })).toBeDisabled();
    expect(screen.getByRole('tab', { name: 'Chiều đi' })).toBeDisabled();
    expect(screen.getByRole('tab', { name: 'Chiều về' })).toBeDisabled();
    expect(screen.getByRole('button', { name: 'Auto-snap toàn chiều' })).toBeDisabled();
    expect(screen.getByRole('button', { name: 'Auto-snap bám đường bộ' })).toBeDisabled();
    expect(screen.getByRole('button', { name: 'Thêm trạm' })).toBeDisabled();
    expect(screen.getByRole('button', { name: 'Di chuyển lên Bến xe Chợ Lớn' })).toBeDisabled();
    expect(screen.getByRole('button', { name: 'Đường thẳng' })).toBeDisabled();
    expect(screen.getByRole('button', { name: 'Chỉnh tay' })).toBeDisabled();
    expect(api.getDirection).toHaveBeenCalledTimes(1);

    await act(async () => {
      saveDeferred.resolve(SAMPLE_DIRECTION);
      await saveDeferred.promise;
    });

    expect(await screen.findByText('Đã lưu 3 trạm.')).toBeInTheDocument();
    expect(screen.getByRole('tab', { name: 'Chiều về' })).toBeEnabled();
    expect(screen.getByRole('button', { name: 'Thêm trạm' })).toBeEnabled();

    await user.click(screen.getByRole('button', { name: 'Auto-snap bám đường bộ' }));

    expect(screen.getByRole('button', { name: 'Thêm trạm' })).toBeDisabled();
    expect(screen.getByRole('button', { name: 'Di chuyển lên Bến xe Chợ Lớn' })).toBeDisabled();
    expect(screen.getByRole('button', { name: 'Đường thẳng' })).toBeDisabled();
    expect(screen.getByRole('button', { name: 'Chỉnh tay' })).toBeDisabled();
    expect(screen.getByRole('button', { name: /Lưu chiều tuyến/ })).toBeDisabled();

    await act(async () => {
      snapDeferred.resolve({
        pathPoints: '106.6983,10.7721 106.692,10.776',
        points: [
          { lat: 10.7721, lng: 106.6983 },
          { lat: 10.776, lng: 106.692 },
        ],
        lengthMeters: 810,
        snapped: true,
        warning: null,
      });
      await snapDeferred.promise;
    });

    await waitFor(() => {
      expect(screen.getByRole('button', { name: 'Thêm trạm' })).toBeEnabled();
      expect(screen.getByRole('button', { name: /Lưu chiều tuyến/ })).toBeEnabled();
    });
  });

  it('ignores stale save completion and rejection when direction session changes', async () => {
    const user = userEvent.setup();
    const routesDeferred = createDeferred<{ items: AdminRouteDto[]; total: number }>();
    const saveDeferred = createDeferred<AdminDirectionDetailDto>();
    const staleDirection: AdminDirectionDetailDto = {
      id: 'R999:0',
      routeId: 999,
      direction: 0,
      name: 'Trạm Cũ',
      visits: [
        {
          stationOrder: 1,
          stopId: 901,
          stopName: 'Trạm Cũ 1',
          stopAddress: 'Quận 9',
          lat: 10.8,
          lng: 106.8,
          pathPoints: '',
          lengthMeters: 0,
        },
      ],
    };

    const api = createMockApiClient({
      listRoutes: vi.fn().mockReturnValue(routesDeferred.promise),
      getDirection: vi.fn().mockImplementation(async (id: string) =>
        id === 'R999:0' ? staleDirection : SAMPLE_DIRECTION,
      ),
      updateDirectionVisits: vi.fn().mockReturnValue(saveDeferred.promise),
    });

    render(
      <MemoryRouter initialEntries={['/directions?routeId=999&direction=0']}>
        <ApiProvider client={api}>
          <DirectionEditorPage />
        </ApiProvider>
      </MemoryRouter>,
    );

    expect(await screen.findByText('Trạm Cũ 1')).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: /Lưu chiều tuyến/ }));

    await act(async () => {
      routesDeferred.resolve({ items: [SAMPLE_ROUTE], total: 1 });
      await routesDeferred.promise;
    });

    expect(await screen.findByText('Bến Thành')).toBeInTheDocument();

    await act(async () => {
      saveDeferred.resolve({
        ...staleDirection,
        visits: [
          {
            ...staleDirection.visits[0],
            stopName: 'Trạm Cũ Đã Ghi Đè',
          },
        ],
      });
      await saveDeferred.promise;
    });

    expect(screen.queryByText('Trạm Cũ Đã Ghi Đè')).not.toBeInTheDocument();
    expect(screen.queryByText('Đã lưu 1 trạm.')).not.toBeInTheDocument();
    expect(screen.getByText('Bến Thành')).toBeInTheDocument();
  });

  it('ignores stale save error when direction session changes', async () => {
    const user = userEvent.setup();
    const routesDeferred = createDeferred<{ items: AdminRouteDto[]; total: number }>();
    const saveDeferred = createDeferred<AdminDirectionDetailDto>();
    const staleDirection: AdminDirectionDetailDto = {
      id: 'R999:0',
      routeId: 999,
      direction: 0,
      name: 'Trạm Cũ',
      visits: [
        {
          stationOrder: 1,
          stopId: 901,
          stopName: 'Trạm Cũ Lỗi',
          stopAddress: 'Quận 9',
          lat: 10.8,
          lng: 106.8,
          pathPoints: '',
          lengthMeters: 0,
        },
      ],
    };

    const api = createMockApiClient({
      listRoutes: vi.fn().mockReturnValue(routesDeferred.promise),
      getDirection: vi.fn().mockImplementation(async (id: string) =>
        id === 'R999:0' ? staleDirection : SAMPLE_DIRECTION,
      ),
      updateDirectionVisits: vi.fn().mockReturnValue(saveDeferred.promise),
    });

    render(
      <MemoryRouter initialEntries={['/directions?routeId=999&direction=0']}>
        <ApiProvider client={api}>
          <DirectionEditorPage />
        </ApiProvider>
      </MemoryRouter>,
    );

    expect(await screen.findByText('Trạm Cũ Lỗi')).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: /Lưu chiều tuyến/ }));

    await act(async () => {
      routesDeferred.resolve({ items: [SAMPLE_ROUTE], total: 1 });
      await routesDeferred.promise;
    });

    expect(await screen.findByText('Bến Thành')).toBeInTheDocument();

    await act(async () => {
      saveDeferred.reject(new Error('Stale save failure'));
      await saveDeferred.promise.catch(() => {});
    });

    expect(screen.queryByText('Stale save failure')).not.toBeInTheDocument();
    expect(screen.getByText('Bến Thành')).toBeInTheDocument();
  });
});
