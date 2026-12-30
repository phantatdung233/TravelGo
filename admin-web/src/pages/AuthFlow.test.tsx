import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { describe, expect, it } from 'vitest';
import { ApiError } from '../api/client';
import { App } from '../App';
import { createMockApiClient } from '../test/mockApiClient';

describe('Auth login gate and session lifecycle', () => {
  it('redirects unauthenticated visitors to login, shows Vietnamese error on 401, unlocks shell on success, and logs out back to login', async () => {
    const user = userEvent.setup();
    const api = createMockApiClient({
      checkAuth: vi
        .fn()
        .mockRejectedValue(
          new ApiError({ status: 401, code: 'UNAUTHORIZED', message: 'Chưa đăng nhập' }),
        ),
      login: vi
        .fn()
        .mockRejectedValueOnce(
          new ApiError({
            status: 401,
            code: 'INVALID_CREDENTIALS',
            message: 'Mật khẩu quản trị không đúng',
          }),
        )
        .mockResolvedValueOnce({ authenticated: true }),
      logout: vi.fn().mockResolvedValue({ authenticated: false }),
      listRoutes: vi.fn().mockResolvedValue({ items: [], total: 0 }),
    });

    render(
      <MemoryRouter initialEntries={['/routes']}>
        <App apiClient={api} />
      </MemoryRouter>,
    );

    // Boot check fails -> redirected to login
    const passwordInput = await screen.findByLabelText('Mật khẩu quản trị');
    expect(screen.getByRole('heading', { name: 'TravelGo Admin CMS' })).toBeInTheDocument();

    // Invalid password shows Vietnamese error
    await user.type(passwordInput, 'sai-mat-khau');
    await user.click(screen.getByRole('button', { name: 'Đăng nhập' }));

    expect(await screen.findByRole('alert')).toHaveTextContent('Mật khẩu quản trị không đúng');

    // Valid password logs in and unlocks AdminLayout
    await user.clear(passwordInput);
    await user.type(passwordInput, 'admin-secret');
    await user.click(screen.getByRole('button', { name: 'Đăng nhập' }));

    expect(
      await screen.findByRole('heading', { name: 'Tuyến xe buýt' }),
    ).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Trạm dừng' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Chiều & Lộ trình' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Phát hành' })).toBeInTheDocument();

    // Logout returns to login screen
    await user.click(screen.getByRole('button', { name: 'Đăng xuất' }));

    await waitFor(() => {
      expect(api.logout).toHaveBeenCalledTimes(1);
    });
    expect(await screen.findByLabelText('Mật khẩu quản trị')).toBeInTheDocument();
  });
});
