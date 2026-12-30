import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { describe, expect, it } from 'vitest';
import type { AdminRouteDto } from '../api/types';
import { ApiProvider } from '../context/ApiContext';
import { createMockApiClient } from '../test/mockApiClient';
import { RoutesPage } from './RoutesPage';

const SAMPLE_ROUTES: AdminRouteDto[] = [
  {
    id: 1,
    routeNo: '01',
    name: 'Bến Thành - Bến xe Chợ Lớn',
    type: 'Phổ thông - Có trợ giá',
    operator: 'Công ty TNHH MTV Xe khách Sài Gòn',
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
    directions: [
      { id: 'R1:0', direction: 0, name: 'Bến Thành → Chợ Lớn', stopCount: 24 },
      { id: 'R1:1', direction: 1, name: 'Chợ Lớn → Bến Thành', stopCount: 23 },
    ],
  },
  {
    id: 2,
    routeNo: 'D4',
    name: 'Vinhomes Grand Park - Bến xe Buýt Sài Gòn',
    type: 'Phổ thông - VinBus',
    operator: 'VinBus',
    fareVnd: 7000,
    headwayMin: 15,
    headwayMax: 20,
    startMinutes: 300,
    endMinutes: 1320,
    timeOfTrip: '55',
    totalTrip: '90',
    timetableIn: '05:00 - 22:00',
    timetableOut: '05:00 - 22:00',
    status: 'DRAFT',
    updatedAt: '2026-12-31T00:00:00.000Z',
    directions: [
      { id: 'R2:0', direction: 0, name: 'Vinhomes → Sài Gòn', stopCount: 18 },
      { id: 'R2:1', direction: 1, name: 'Sài Gòn → Vinhomes', stopCount: 18 },
    ],
  },
];

describe('RoutesPage', () => {
  it('filters routes by search, status, and category', async () => {
    const user = userEvent.setup();
    const api = createMockApiClient({
      listRoutes: vi.fn().mockResolvedValue({
        items: SAMPLE_ROUTES,
        total: SAMPLE_ROUTES.length,
      }),
    });

    render(
      <MemoryRouter>
        <ApiProvider client={api}>
          <RoutesPage />
        </ApiProvider>
      </MemoryRouter>,
    );

    expect(await screen.findByText('Bến Thành - Bến xe Chợ Lớn')).toBeInTheDocument();
    expect(screen.getByText('Vinhomes Grand Park - Bến xe Buýt Sài Gòn')).toBeInTheDocument();

    // Filter by status = DRAFT
    await user.selectOptions(screen.getByLabelText('Lọc theo trạng thái'), 'DRAFT');
    await waitFor(() => {
      expect(api.listRoutes).toHaveBeenLastCalledWith({
        q: undefined,
        status: 'DRAFT',
        category: undefined,
      });
    });

    // Filter by category = vinbus
    await user.selectOptions(screen.getByLabelText('Lọc theo nhóm tuyến'), 'vinbus');
    await waitFor(() => {
      expect(api.listRoutes).toHaveBeenLastCalledWith({
        q: undefined,
        status: 'DRAFT',
        category: 'vinbus',
      });
    });

    // Search query
    await user.type(screen.getByLabelText('Tìm kiếm tuyến'), 'D4');
    await waitFor(() => {
      expect(api.listRoutes).toHaveBeenLastCalledWith({
        q: 'D4',
        status: 'DRAFT',
        category: 'vinbus',
      });
    });
  });

  it('creates a DRAFT route and edits an existing route to PUBLISHED', async () => {
    const user = userEvent.setup();
    const createdRoute: AdminRouteDto = {
      ...SAMPLE_ROUTES[1],
      id: 99,
      routeNo: '150',
      name: 'Bến xe Chợ Lớn - Ngã ba Tân Vạn',
      operator: 'HTX 19/5',
      fareVnd: 6000,
      status: 'DRAFT',
    };

    const api = createMockApiClient({
      listRoutes: vi.fn().mockResolvedValue({ items: [SAMPLE_ROUTES[0]], total: 1 }),
      createRoute: vi.fn().mockResolvedValue(createdRoute),
      updateRoute: vi.fn().mockResolvedValue({
        ...SAMPLE_ROUTES[0],
        fareVnd: 6000,
        status: 'PUBLISHED',
      }),
    });

    render(
      <MemoryRouter>
        <ApiProvider client={api}>
          <RoutesPage />
        </ApiProvider>
      </MemoryRouter>,
    );

    expect(await screen.findByText('Bến Thành - Bến xe Chợ Lớn')).toBeInTheDocument();

    // Create new DRAFT route
    await user.click(screen.getByRole('button', { name: 'Tạo tuyến mới' }));
    await user.type(screen.getByLabelText('Số hiệu tuyến *'), '150');
    await user.type(screen.getByLabelText('Tên tuyến *'), 'Bến xe Chợ Lớn - Ngã ba Tân Vạn');
    await user.type(screen.getByLabelText('Đơn vị vận hành *'), 'HTX 19/5');
    await user.clear(screen.getByLabelText('Giá vé (VNĐ) *'));
    await user.type(screen.getByLabelText('Giá vé (VNĐ) *'), '6000');
    await user.click(screen.getByRole('button', { name: 'Tạo tuyến' }));

    await waitFor(() => {
      expect(api.createRoute).toHaveBeenCalledWith(
        expect.objectContaining({
          routeNo: '150',
          name: 'Bến xe Chợ Lớn - Ngã ba Tân Vạn',
          operator: 'HTX 19/5',
          fareVnd: 6000,
          startMinutes: 300,
          endMinutes: 1230,
          status: 'DRAFT',
        }),
      );
    });

    // Edit existing route
    await user.click(screen.getByRole('button', { name: 'Sửa tuyến 01' }));
    const fareInput = screen.getByLabelText('Giá vé (VNĐ) *');
    await user.clear(fareInput);
    await user.type(fareInput, '6000');
    await user.selectOptions(screen.getByLabelText('Trạng thái *'), 'PUBLISHED');
    await user.click(screen.getByRole('button', { name: 'Lưu thay đổi' }));

    await waitFor(() => {
      expect(api.updateRoute).toHaveBeenCalledWith(
        1,
        expect.objectContaining({
          routeNo: '01',
          fareVnd: 6000,
          status: 'PUBLISHED',
        }),
      );
    });
  });

  it('allows saving incomplete DRAFT routes with minimal fields, flexible integer fares, and sends partial ARCHIVED patch', async () => {
    const user = userEvent.setup();
    const api = createMockApiClient({
      listRoutes: vi.fn().mockResolvedValue({ items: [SAMPLE_ROUTES[0]], total: 1 }),
      createRoute: vi.fn().mockResolvedValue({
        ...SAMPLE_ROUTES[1],
        id: 100,
        routeNo: '99',
        name: 'Tuyến nháp tối giản',
        operator: '',
        fareVnd: 5200,
        headwayMin: 0,
        headwayMax: 0,
        timeOfTrip: '',
        status: 'DRAFT',
      }),
      updateRoute: vi.fn().mockResolvedValue({
        ...SAMPLE_ROUTES[0],
        status: 'ARCHIVED',
      }),
    });

    render(
      <MemoryRouter>
        <ApiProvider client={api}>
          <RoutesPage />
        </ApiProvider>
      </MemoryRouter>,
    );

    expect(await screen.findByText('Bến Thành - Bến xe Chợ Lớn')).toBeInTheDocument();

    // Create minimal DRAFT route: blank operator, fare = 5200 (not multiple of 500), headway 0, blank timeOfTrip
    await user.click(screen.getByRole('button', { name: 'Tạo tuyến mới' }));
    await user.type(screen.getByLabelText('Số hiệu tuyến *'), '99');
    await user.type(screen.getByLabelText('Tên tuyến *'), 'Tuyến nháp tối giản');
    const fareInput = screen.getByLabelText('Giá vé (VNĐ) *');
    await user.clear(fareInput);
    await user.type(fareInput, '5200');
    const headwayMinInput = screen.getByLabelText('Giãn cách min (phút)');
    const headwayMaxInput = screen.getByLabelText('Giãn cách max (phút)');
    await user.clear(headwayMinInput);
    await user.type(headwayMinInput, '0');
    await user.clear(headwayMaxInput);
    await user.type(headwayMaxInput, '0');
    await user.clear(screen.getByLabelText('Thời gian chuyến (phút)'));
    await user.click(screen.getByRole('button', { name: 'Tạo tuyến' }));

    await waitFor(() => {
      expect(api.createRoute).toHaveBeenCalledWith(
        expect.objectContaining({
          routeNo: '99',
          name: 'Tuyến nháp tối giản',
          operator: '',
          fareVnd: 5200,
          headwayMin: 0,
          headwayMax: 0,
          timeOfTrip: '',
          status: 'DRAFT',
        }),
      );
    });

    // Archive route sends partial { status: 'ARCHIVED' }
    await user.click(screen.getByRole('button', { name: 'Lưu trữ tuyến 01' }));
    await waitFor(() => {
      expect(api.updateRoute).toHaveBeenCalledWith(1, { status: 'ARCHIVED' });
    });
  });
});
