import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { describe, expect, it } from 'vitest';
import type { AdminDirectionDetailDto, AdminRouteDto } from '../api/types';
import { ApiProvider } from '../context/ApiContext';
import { createMockApiClient } from '../test/mockApiClient';
import { DirectionEditorPage } from './DirectionEditorPage';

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
});
