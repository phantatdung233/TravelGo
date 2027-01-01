import { vi, type Mock } from 'vitest';
import type { AdminApiClient } from '../api/client';

type MockedAdminApiClient = {
  [K in keyof AdminApiClient]: Mock<AdminApiClient[K]>;
};

export function createMockApiClient(
  overrides: Partial<MockedAdminApiClient> = {},
): MockedAdminApiClient {
  return {
    setUnauthorizedHandler: vi.fn(),
    getHealth: vi.fn().mockResolvedValue({ status: 'ok', activeVersion: '1.0.0' }),
    login: vi.fn().mockResolvedValue({ authenticated: true }),
    logout: vi.fn().mockResolvedValue({ authenticated: false }),
    checkAuth: vi.fn().mockResolvedValue({ authenticated: true }),
    listRoutes: vi.fn().mockResolvedValue({ items: [], total: 0 }),
    createRoute: vi.fn(),
    updateRoute: vi.fn(),
    deleteRoute: vi.fn().mockResolvedValue({ deleted: true }),
    listStops: vi.fn().mockResolvedValue({ items: [], total: 0 }),
    getStop: vi.fn(),
    createStop: vi.fn(),
    updateStop: vi.fn(),
    deleteStop: vi.fn().mockResolvedValue({ deleted: true }),
    getDirection: vi.fn(),
    updateDirectionVisits: vi.fn(),
    snapRoute: vi.fn(),
    validateRelease: vi.fn(),
    publishRelease: vi.fn(),
    listReleases: vi.fn().mockResolvedValue({ items: [] }),
    rollbackRelease: vi.fn(),
    ...overrides,
  };
}
