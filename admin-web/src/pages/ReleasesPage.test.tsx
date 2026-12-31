import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { describe, expect, it } from 'vitest';
import { ApiError } from '../api/client';
import type { AdminReleaseDto, ValidationReportDto } from '../api/types';
import { App } from '../App';
import { ApiProvider } from '../context/ApiContext';
import { createMockApiClient } from '../test/mockApiClient';
import { ReleasesPage } from './ReleasesPage';

const INITIAL_RELEASES: AdminReleaseDto[] = [
  {
    version: '1.1.0',
    releasedAt: '2026-12-31T02:00:00+07:00',
    sizeBytes: 790000,
    sha256: 'bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb',
    url: '/api/releases/1.1.0/package.zip',
    notes: 'Cập nhật giá vé tuyến 01',
    rollbackFromVersion: null,
    counts: { routes: 118, directions: 236, stops: 4279, stopVisits: 9888 },
    isActive: true,
  },
  {
    version: '1.0.0',
    releasedAt: '2026-12-31T00:00:00+07:00',
    sizeBytes: 788146,
    sha256: 'aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa',
    url: '/api/releases/1.0.0/package.zip',
    notes: 'Initial baseline release',
    rollbackFromVersion: null,
    counts: { routes: 118, directions: 236, stops: 4279, stopVisits: 9888 },
    isActive: false,
  },
];

const INVALID_REPORT: ValidationReportDto = {
  valid: false,
  errors: [
    {
      code: 'EMPTY_PATH_POINTS',
      routeId: 1,
      routeNo: '01',
      directionId: 'R1:0',
      stationOrder: 4,
      message: 'Đoạn hình dạng không được để trống ở lượt trạm #4.',
    },
  ],
  warnings: [
    {
      code: 'ORPHAN_STOPS_EXCLUDED',
      message: 'Có 2 trạm mồ côi sẽ được tự động loại trừ khỏi snapshot.',
    },
  ],
  counts: { routes: 118, directions: 236, stops: 4279, stopVisits: 9888 },
};

const VALID_REPORT: ValidationReportDto = {
  valid: true,
  errors: [],
  warnings: [],
  counts: { routes: 118, directions: 236, stops: 4279, stopVisits: 9888 },
};

describe('ReleasesPage', () => {
  it('validates dataset showing errors vs valid counts, publishes SemVer release, and rolls back archived release', async () => {
    const user = userEvent.setup();
    const publishedRelease: AdminReleaseDto = {
      ...INITIAL_RELEASES[0],
      version: '1.2.0',
      notes: 'Thêm tuyến D4 mới',
      isActive: true,
    };
    const rolledBackRelease: AdminReleaseDto = {
      ...INITIAL_RELEASES[1],
      version: '1.2.1',
      notes: 'Rollback về dữ liệu v1.0.0',
      rollbackFromVersion: '1.0.0',
      isActive: true,
    };

    const api = createMockApiClient({
      listReleases: vi
        .fn()
        .mockResolvedValueOnce({ items: INITIAL_RELEASES })
        .mockResolvedValueOnce({
          items: [
            publishedRelease,
            { ...INITIAL_RELEASES[0], isActive: false },
            INITIAL_RELEASES[1],
          ],
        })
        .mockResolvedValueOnce({
          items: [
            rolledBackRelease,
            { ...publishedRelease, isActive: false },
            { ...INITIAL_RELEASES[0], isActive: false },
            INITIAL_RELEASES[1],
          ],
        }),
      validateRelease: vi
        .fn()
        .mockResolvedValueOnce(INVALID_REPORT)
        .mockResolvedValueOnce(VALID_REPORT),
      publishRelease: vi
        .fn()
        .mockRejectedValueOnce(
          new ApiError({
            status: 422,
            code: 'VALIDATION_FAILED',
            message: 'Validation failed',
            report: INVALID_REPORT,
          }),
        )
        .mockResolvedValueOnce(publishedRelease),
      rollbackRelease: vi.fn().mockResolvedValue(rolledBackRelease),
    });

    render(
      <MemoryRouter>
        <ApiProvider client={api}>
          <ReleasesPage />
        </ApiProvider>
      </MemoryRouter>,
    );

    // Release history loads
    expect(await screen.findByText('v1.1.0')).toBeInTheDocument();
    expect(screen.getByText('v1.0.0')).toBeInTheDocument();

    // 1. Validate returning structured errors + warnings
    await user.click(screen.getByRole('button', { name: 'Kiểm định dữ liệu' }));
    expect(
      await screen.findByText('Đoạn hình dạng không được để trống ở lượt trạm #4.'),
    ).toBeInTheDocument();
    expect(screen.getByText('R1:0')).toBeInTheDocument();
    expect(screen.getByText('Lượt trạm #4')).toBeInTheDocument();
    expect(
      screen.getByText(/Có 2 trạm mồ côi sẽ được tự động loại trừ/),
    ).toBeInTheDocument();

    // 2. Publish blocked by 422 displays inline error
    await user.click(screen.getByLabelText(/Minor/i));
    await user.type(screen.getByLabelText('Ghi chú phát hành'), 'Thêm tuyến D4 mới');
    await user.click(screen.getByRole('button', { name: 'Phát hành phiên bản mới' }));
    expect(
      await screen.findByText('Phát hành bị chặn do dữ liệu chưa vượt qua kiểm định.'),
    ).toBeInTheDocument();

    // 3. Re-validate valid -> publish succeeds
    await user.click(screen.getByRole('button', { name: 'Kiểm định dữ liệu' }));
    expect(
      await screen.findByText('Dữ liệu hợp lệ — Sẵn sàng phát hành phiên bản mới.'),
    ).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Phát hành phiên bản mới' }));
    await waitFor(() => {
      expect(api.publishRelease).toHaveBeenLastCalledWith({
        bump: 'minor',
        notes: 'Thêm tuyến D4 mới',
      });
    });
    expect(await screen.findByText('v1.2.0')).toBeInTheDocument();

    // 4. Rollback archived release v1.0.0 with confirmation dialog
    const rollbackButtons = screen.getAllByRole('button', { name: 'Rollback' });
    // Last rollback button corresponds to v1.0.0
    await user.click(rollbackButtons[rollbackButtons.length - 1]);
    expect(
      await screen.findByText('Rollback về dữ liệu v1.0.0?'),
    ).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Xác nhận Rollback' }));
    await waitFor(() => {
      expect(api.rollbackRelease).toHaveBeenCalledWith('1.0.0', {
        notes: 'Rollback về dữ liệu v1.0.0',
      });
    });

    expect(await screen.findByText('v1.2.1')).toBeInTheDocument();
    expect(screen.getByText('Rollback từ v1.0.0')).toBeInTheDocument();
  });

  it('deep-links validation errors for direction 1 with direction=1 and refreshes AdminLayout sidebar version after publish and rollback', async () => {
    const user = userEvent.setup();
    const publishedRelease: AdminReleaseDto = {
      ...INITIAL_RELEASES[0],
      version: '1.2.0',
      notes: 'Phát hành mới',
      isActive: true,
    };
    const rolledBackRelease: AdminReleaseDto = {
      ...INITIAL_RELEASES[1],
      version: '1.2.1',
      notes: 'Rollback về dữ liệu v1.0.0',
      rollbackFromVersion: '1.0.0',
      isActive: true,
    };

    const dir1InvalidReport: ValidationReportDto = {
      valid: false,
      errors: [
        {
          code: 'MISSING_PATH_POINTS',
          routeId: 7,
          routeNo: '07',
          directionId: 'R7:1',
          stationOrder: 2,
          message: 'Thiếu pathPoints tại chiều R7:1.',
        },
      ],
      warnings: [],
      counts: { routes: 118, directions: 236, stops: 4279, stopVisits: 9888 },
    };

    const api = createMockApiClient({
      checkAuth: vi.fn().mockResolvedValue({ authenticated: true }),
      getHealth: vi
        .fn()
        .mockResolvedValueOnce({ status: 'ok', activeVersion: '1.1.0' })
        .mockResolvedValueOnce({ status: 'ok', activeVersion: '1.2.0' })
        .mockResolvedValueOnce({ status: 'ok', activeVersion: '1.2.1' }),
      listReleases: vi
        .fn()
        .mockResolvedValueOnce({ items: INITIAL_RELEASES })
        .mockResolvedValueOnce({
          items: [
            publishedRelease,
            { ...INITIAL_RELEASES[0], isActive: false },
            INITIAL_RELEASES[1],
          ],
        })
        .mockResolvedValueOnce({
          items: [
            rolledBackRelease,
            { ...publishedRelease, isActive: false },
            { ...INITIAL_RELEASES[0], isActive: false },
            INITIAL_RELEASES[1],
          ],
        }),
      validateRelease: vi.fn().mockResolvedValue(dir1InvalidReport),
      publishRelease: vi.fn().mockResolvedValue(publishedRelease),
      rollbackRelease: vi.fn().mockResolvedValue(rolledBackRelease),
    });

    render(
      <MemoryRouter initialEntries={['/releases']}>
        <App apiClient={api} />
      </MemoryRouter>,
    );

    // Sidebar shows initial active version v1.1.0
    const sidebar = await screen.findByRole('complementary');
    await waitFor(() => {
      expect(sidebar).toHaveTextContent('v1.1.0');
    });

    // Validate -> R7:1 issue deep-links to /directions?routeId=7&direction=1
    await user.click(screen.getByRole('button', { name: 'Kiểm định dữ liệu' }));
    const openLink = await screen.findByRole('link', { name: 'Mở lộ trình' });
    expect(openLink).toHaveAttribute('href', '/directions?routeId=7&direction=1');

    // Publish -> sidebar updates immediately to v1.2.0
    await user.click(screen.getByRole('button', { name: 'Phát hành phiên bản mới' }));
    await waitFor(() => {
      expect(sidebar).toHaveTextContent('v1.2.0');
    });

    // Rollback to v1.0.0 -> sidebar updates immediately to v1.2.1
    const rollbackButtons = screen.getAllByRole('button', { name: 'Rollback' });
    await user.click(rollbackButtons[rollbackButtons.length - 1]);
    await user.click(await screen.findByRole('button', { name: 'Xác nhận Rollback' }));
    await waitFor(() => {
      expect(sidebar).toHaveTextContent('v1.2.1');
    });
  });
});
