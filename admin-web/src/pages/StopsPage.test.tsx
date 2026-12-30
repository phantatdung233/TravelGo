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

  it('paginates through all 4,279 stops, changes page size up to 5000, and rejects blank lat/lng', async () => {
    const user = userEvent.setup();
    const makeBatch = (offset: number, count: number): AdminStopDto[] =>
      Array.from({ length: count }, (_, idx) => ({
        id: offset + idx + 1,
        name: `Trạm ${offset + idx + 1}`,
        address: 'TP.HCM',
        lat: 10.77,
        lng: 106.69,
        searchKey: `tram ${offset + idx + 1}`,
        updatedAt: '2026-12-31T00:00:00.000Z',
      }));

    const api = createMockApiClient({
      listStops: vi.fn().mockImplementation(async (query) => {
        const limit = query?.limit ?? 200;
        const offset = query?.offset ?? 0;
        const count = Math.min(limit, Math.max(0, 4279 - offset));
        return {
          items: makeBatch(offset, Math.min(count, 2)), // keep DOM light in test while honoring offset/limit
          total: 4279,
        };
      }),
    });

    render(
      <MemoryRouter>
        <ApiProvider client={api}>
          <StopsPage />
        </ApiProvider>
      </MemoryRouter>,
    );

    expect(await screen.findByText('Đang hiển thị 1–2 / 4279 trạm')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Trang trước' })).toBeDisabled();
    expect(screen.getByRole('button', { name: 'Trang sau' })).toBeEnabled();

    // Next page -> offset 200
    await user.click(screen.getByRole('button', { name: 'Trang sau' }));
    await waitFor(() => {
      expect(api.listStops).toHaveBeenLastCalledWith({
        q: undefined,
        limit: 200,
        offset: 200,
      });
    });
    expect(await screen.findByText('Đang hiển thị 201–202 / 4279 trạm')).toBeInTheDocument();

    // Previous page -> offset 0
    await user.click(screen.getByRole('button', { name: 'Trang trước' }));
    await waitFor(() => {
      expect(api.listStops).toHaveBeenLastCalledWith({
        q: undefined,
        limit: 200,
        offset: 0,
      });
    });

    // Switch page size to 5000 ("Tất cả (5000)")
    await user.selectOptions(screen.getByLabelText('Số trạm mỗi trang'), '5000');
    await waitFor(() => {
      expect(api.listStops).toHaveBeenLastCalledWith({
        q: undefined,
        limit: 5000,
        offset: 0,
      });
    });

    // Blank lat/lng must be rejected instead of coercing "" -> 0
    await user.click(screen.getByRole('button', { name: 'Thêm trạm' }));
    await user.type(screen.getByLabelText('Tên trạm *'), 'Trạm rỗng toạ độ');
    await user.clear(screen.getByLabelText('Vĩ độ (lat)'));
    await user.clear(screen.getByLabelText('Kinh độ (lng)'));
    await user.click(screen.getByRole('button', { name: 'Tạo trạm mới' }));

    expect(
      await screen.findByText('Toạ độ vĩ độ / kinh độ không được để trống.'),
    ).toBeInTheDocument();
    expect(api.createStop).not.toHaveBeenCalled();
  });
});
