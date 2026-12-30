import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { describe, expect, it } from 'vitest';
import { ApiError } from '../api/client';
import type { AdminStopDto } from '../api/types';
import { ApiProvider } from '../context/ApiContext';
import { createMockApiClient } from '../test/mockApiClient';
import { StopsPage } from './StopsPage';

const SAMPLE_STOPS: AdminStopDto[] = [
  {
    id: 35,
    name: 'Bến Thành',
    address: 'Quận 1',
    lat: 10.7721,
    lng: 106.6983,
    searchKey: 'ben thanh quan 1',
    updatedAt: '2026-12-31T00:00:00.000Z',
    routeRefs: [
      { routeId: 1, routeNo: '01', direction: 0 },
      { routeId: 3, routeNo: '03', direction: 1 },
    ],
  },
];

describe('StopsPage', () => {
  it('searches stops, edits stop details, and displays 409 STOP_IN_USE referencing routes on delete', async () => {
    const user = userEvent.setup();
    const api = createMockApiClient({
      listStops: vi.fn().mockResolvedValue({ items: SAMPLE_STOPS, total: 1 }),
      getStop: vi.fn().mockResolvedValue(SAMPLE_STOPS[0]),
      updateStop: vi.fn().mockResolvedValue({
        ...SAMPLE_STOPS[0],
        name: 'Công trường Bến Thành',
        address: 'Lê Lợi, Quận 1',
      }),
      deleteStop: vi.fn().mockRejectedValue(
        new ApiError({
          status: 409,
          code: 'STOP_IN_USE',
          message: 'Không thể xoá trạm Bến Thành vì đang được sử dụng.',
          referencingRoutes: [
            { routeId: 1, routeNo: '01', direction: 0 },
            { routeId: 3, routeNo: '03', direction: 1 },
          ],
        }),
      ),
    });

    render(
      <MemoryRouter>
        <ApiProvider client={api}>
          <StopsPage />
        </ApiProvider>
      </MemoryRouter>,
    );

    // Search stops
    const searchInput = screen.getByLabelText('Tìm kiếm trạm');
    await user.type(searchInput, 'Bến Thành');
    await waitFor(() => {
      expect(api.listStops).toHaveBeenLastCalledWith({
        q: 'Bến Thành',
        limit: 200,
        offset: 0,
      });
    });

    // Select stop -> loads routeRefs
    await user.click(await screen.findByRole('button', { name: /Bến Thành/i }));
    expect(await screen.findByText(/Tuyến 01/)).toBeInTheDocument();
    expect(screen.getByText(/Tuyến 03/)).toBeInTheDocument();

    // Edit stop name & address
    const nameInput = screen.getByLabelText('Tên trạm *');
    const addrInput = screen.getByLabelText('Địa chỉ');
    await user.clear(nameInput);
    await user.type(nameInput, 'Công trường Bến Thành');
    await user.clear(addrInput);
    await user.type(addrInput, 'Lê Lợi, Quận 1');
    await user.click(screen.getByRole('button', { name: 'Lưu thay đổi' }));

    await waitFor(() => {
      expect(api.updateStop).toHaveBeenCalledWith(35, {
        name: 'Công trường Bến Thành',
        address: 'Lê Lợi, Quận 1',
        lat: 10.7721,
        lng: 106.6983,
      });
    });

    // Delete stop -> 409 STOP_IN_USE dialog lists referencing routes
    await user.click(screen.getByRole('button', { name: 'Xoá trạm' }));
    const confirmButtons = screen.getAllByRole('button', { name: 'Xoá trạm' });
    await user.click(confirmButtons[confirmButtons.length - 1]);

    expect(
      await screen.findByText('Không thể xoá trạm đang được sử dụng'),
    ).toBeInTheDocument();
    expect(screen.getByText(/Tuyến 01 — Chiều đi/)).toBeInTheDocument();
    expect(screen.getByText(/Tuyến 03 — Chiều về/)).toBeInTheDocument();
  });

  it('creates a new stop in add mode', async () => {
    const user = userEvent.setup();
    const api = createMockApiClient({
      listStops: vi.fn().mockResolvedValue({ items: [], total: 0 }),
      createStop: vi.fn().mockResolvedValue({
        id: 500,
        name: 'Trạm Công viên Tao Đàn',
        address: 'Nguyễn Thị Minh Khai, Q.1',
        lat: 10.7745,
        lng: 106.6928,
        searchKey: 'tram cong vien tao dan',
        updatedAt: '2026-12-31T00:00:00.000Z',
        routeRefs: [],
      }),
    });

    render(
      <MemoryRouter>
        <ApiProvider client={api}>
          <StopsPage />
        </ApiProvider>
      </MemoryRouter>,
    );

    await user.click(screen.getByRole('button', { name: 'Thêm trạm' }));
    await user.type(screen.getByLabelText('Tên trạm *'), 'Trạm Công viên Tao Đàn');
    await user.type(screen.getByLabelText('Địa chỉ'), 'Nguyễn Thị Minh Khai, Q.1');
    await user.clear(screen.getByLabelText('Vĩ độ (lat)'));
    await user.type(screen.getByLabelText('Vĩ độ (lat)'), '10.7745');
    await user.clear(screen.getByLabelText('Kinh độ (lng)'));
    await user.type(screen.getByLabelText('Kinh độ (lng)'), '106.6928');
    await user.click(screen.getByRole('button', { name: 'Tạo trạm mới' }));

    await waitFor(() => {
      expect(api.createStop).toHaveBeenCalledWith({
        name: 'Trạm Công viên Tao Đàn',
        address: 'Nguyễn Thị Minh Khai, Q.1',
        lat: 10.7745,
        lng: 106.6928,
      });
    });
  });
});
