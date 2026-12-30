import { useCallback, useEffect, useMemo, useState } from 'react';
import { NavLink, Outlet } from 'react-router-dom';
import {
  Bus,
  LogOut,
  MapPin,
  Menu,
  PackageCheck,
  Route as RouteIcon,
  X,
} from 'lucide-react';
import { useApiClient } from '../context/ApiContext';
import { useAuth } from '../context/AuthContext';
import { ReleaseRefreshContext } from '../context/ReleaseRefreshContext';

const NAV_ITEMS = [
  { to: '/routes', label: 'Tuyến xe buýt', icon: Bus },
  { to: '/stops', label: 'Trạm dừng', icon: MapPin },
  { to: '/directions', label: 'Chiều & Lộ trình', icon: RouteIcon },
  { to: '/releases', label: 'Phát hành', icon: PackageCheck },
] as const;

export function AdminLayout() {
  const api = useApiClient();
  const { logout } = useAuth();
  const [activeVersion, setActiveVersion] = useState<string | null>(null);
  const [mobileMenuOpen, setMobileMenuOpen] = useState(false);
  const [loggingOut, setLoggingOut] = useState(false);

  const refreshActiveVersion = useCallback(async () => {
    try {
      const res = await api.getHealth();
      setActiveVersion(res.activeVersion);
    } catch {
      // Non-blocking status badge
    }
  }, [api]);

  useEffect(() => {
    let active = true;
    api
      .getHealth()
      .then((res) => {
        if (active) setActiveVersion(res.activeVersion);
      })
      .catch(() => {
        // Non-blocking status badge
      });
    return () => {
      active = false;
    };
  }, [api]);

  const releaseRefreshValue = useMemo(
    () => ({
      activeVersion,
      setActiveVersion,
      refreshActiveVersion,
    }),
    [activeVersion, refreshActiveVersion],
  );

  const handleLogout = async () => {
    setLoggingOut(true);
    try {
      await logout();
    } finally {
      setLoggingOut(false);
    }
  };

  return (
    <div className="flex min-h-screen bg-[#F4FAF6] text-slate-900">
      {/* Desktop Sidebar */}
      <aside className="hidden w-64 shrink-0 flex-col border-r border-emerald-900/10 bg-white lg:flex">
        <div className="flex items-center gap-3 border-b border-slate-100 px-5 py-5">
          <div className="flex h-10 w-10 items-center justify-center rounded-xl bg-[#006B46] text-white">
            <Bus className="h-5 w-5" />
          </div>
          <div>
            <div className="text-base font-bold tracking-tight text-slate-900">
              TravelGo CMS
            </div>
            <div className="text-xs text-slate-500">Quản trị Bộ dữ liệu nền</div>
          </div>
        </div>

        <nav className="flex-1 space-y-1 px-3 py-4" aria-label="Điều hướng chính">
          {NAV_ITEMS.map(({ to, label, icon: Icon }) => (
            <NavLink
              key={to}
              to={to}
              className={({ isActive }) =>
                `flex items-center gap-3 rounded-xl px-3.5 py-2.5 text-sm font-medium transition-colors ${
                  isActive
                    ? 'bg-[#006B46] text-white'
                    : 'text-slate-700 hover:bg-emerald-50 hover:text-[#006B46]'
                }`
              }
            >
              <Icon className="h-4 w-4 shrink-0" />
              <span>{label}</span>
            </NavLink>
          ))}
        </nav>

        <div className="space-y-3 border-t border-slate-100 p-4">
          <div className="rounded-xl border border-emerald-100 bg-[#F4FAF6] px-3 py-2.5">
            <div className="text-[11px] font-medium uppercase tracking-wide text-slate-500">
              Bản phát hành đang chạy
            </div>
            <div className="mt-0.5 text-sm font-semibold text-[#006B46]">
              {activeVersion ? `v${activeVersion}` : 'Chưa phát hành'}
            </div>
          </div>

          <button
            type="button"
            onClick={handleLogout}
            disabled={loggingOut}
            className="flex w-full items-center justify-center gap-2 rounded-xl border border-slate-200 bg-white px-3.5 py-2 text-sm font-medium text-slate-700 transition-colors hover:border-red-200 hover:bg-red-50 hover:text-[#BA1A1A] disabled:opacity-50"
          >
            <LogOut className="h-4 w-4" />
            <span>{loggingOut ? 'Đang đăng xuất...' : 'Đăng xuất'}</span>
          </button>
        </div>
      </aside>

      {/* Mobile Header + Drawer */}
      <div className="flex min-w-0 flex-1 flex-col">
        <header className="flex items-center justify-between border-b border-slate-200 bg-white px-4 py-3 lg:hidden">
          <div className="flex items-center gap-2.5">
            <div className="flex h-8 w-8 items-center justify-center rounded-lg bg-[#006B46] text-white">
              <Bus className="h-4 w-4" />
            </div>
            <span className="text-sm font-bold text-slate-900">TravelGo CMS</span>
          </div>
          <button
            type="button"
            onClick={() => setMobileMenuOpen((v) => !v)}
            aria-label="Mở menu điều hướng"
            className="rounded-lg p-2 text-slate-600 hover:bg-slate-100"
          >
            {mobileMenuOpen ? <X className="h-5 w-5" /> : <Menu className="h-5 w-5" />}
          </button>
        </header>

        {mobileMenuOpen && (
          <div className="border-b border-slate-200 bg-white px-4 py-3 lg:hidden">
            <nav className="space-y-1">
              {NAV_ITEMS.map(({ to, label, icon: Icon }) => (
                <NavLink
                  key={to}
                  to={to}
                  onClick={() => setMobileMenuOpen(false)}
                  className={({ isActive }) =>
                    `flex items-center gap-3 rounded-xl px-3 py-2 text-sm font-medium ${
                      isActive
                        ? 'bg-[#006B46] text-white'
                        : 'text-slate-700 hover:bg-emerald-50'
                    }`
                  }
                >
                  <Icon className="h-4 w-4" />
                  <span>{label}</span>
                </NavLink>
              ))}
              <button
                type="button"
                onClick={handleLogout}
                disabled={loggingOut}
                className="mt-2 flex w-full items-center gap-3 rounded-xl px-3 py-2 text-sm font-medium text-[#BA1A1A] hover:bg-red-50"
              >
                <LogOut className="h-4 w-4" />
                <span>Đăng xuất</span>
              </button>
            </nav>
          </div>
        )}

        <main className="min-w-0 flex-1 p-4 sm:p-6">
          <ReleaseRefreshContext.Provider value={releaseRefreshValue}>
            <Outlet />
          </ReleaseRefreshContext.Provider>
        </main>
      </div>
    </div>
  );
}
