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
import { TravelGoLogo } from './TravelGoLogo';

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
    <div className="flex min-h-screen bg-[#F4FCF1] text-[#161D17]">
      {/* Desktop Sidebar */}
      <aside className="hidden w-56 shrink-0 flex-col border-r border-[#BCCABC]/70 bg-white lg:flex">
        <div className="tg-brand-gradient flex items-center gap-3 rounded-br-3xl px-5 py-5 text-white">
          <div className="flex h-10 w-10 items-center justify-center rounded-xl border border-white/30 bg-white/15">
            <TravelGoLogo className="h-6 w-6" />
          </div>
          <div className="min-w-0">
            <div className="text-base font-bold tracking-tight">TravelGo</div>
            <div className="text-[11px] font-medium text-white/85">CMS</div>
          </div>
        </div>

        <nav className="flex-1 space-y-1.5 px-3 py-4" aria-label="Điều hướng chính">
          {NAV_ITEMS.map(({ to, label, icon: Icon }) => (
            <NavLink
              key={to}
              to={to}
              className={({ isActive }) =>
                `flex items-center gap-3 rounded-full px-4 py-2.5 text-sm font-medium transition-colors ${
                  isActive
                    ? 'bg-[#0CA656] text-white shadow-xs'
                    : 'text-[#3D4A3F] hover:bg-[#EEF6EB] hover:text-[#0CA656]'
                }`
              }
            >
              <Icon className="h-4 w-4 shrink-0" />
              <span>{label}</span>
            </NavLink>
          ))}
        </nav>

        <div className="space-y-2.5 border-t border-[#E3EAE0] p-4">
          <div className="flex items-center justify-between rounded-2xl border border-[#BCCABC]/60 bg-[#EEF6EB] px-3.5 py-2.5">
            <span className="text-xs font-medium text-[#3D4A3F]">Phiên bản</span>
            <span className="rounded-full bg-white px-2.5 py-0.5 text-xs font-bold text-[#0CA656]">
              {activeVersion ? `v${activeVersion}` : '—'}
            </span>
          </div>

          <button
            type="button"
            onClick={handleLogout}
            disabled={loggingOut}
            className="flex w-full items-center justify-center gap-2 rounded-full border border-[#BCCABC] bg-white px-4 py-2 text-sm font-medium text-[#3D4A3F] transition-colors hover:border-red-200 hover:bg-red-50 hover:text-[#BA1A1A] disabled:opacity-50"
          >
            <LogOut className="h-4 w-4" />
            <span>{loggingOut ? 'Đang thoát...' : 'Đăng xuất'}</span>
          </button>
        </div>
      </aside>

      {/* Mobile Header + Drawer */}
      <div className="flex min-w-0 flex-1 flex-col">
        <header className="tg-brand-gradient flex items-center justify-between rounded-b-2xl px-4 py-3 text-white lg:hidden">
          <div className="flex items-center gap-2.5">
            <div className="flex h-8 w-8 items-center justify-center rounded-xl border border-white/30 bg-white/15">
              <TravelGoLogo className="h-5 w-5" />
            </div>
            <span className="text-sm font-bold tracking-tight">TravelGo CMS</span>
          </div>
          <button
            type="button"
            onClick={() => setMobileMenuOpen((v) => !v)}
            aria-label="Mở menu điều hướng"
            className="rounded-full bg-white/15 p-2 text-white hover:bg-white/25"
          >
            {mobileMenuOpen ? <X className="h-5 w-5" /> : <Menu className="h-5 w-5" />}
          </button>
        </header>

        {mobileMenuOpen && (
          <div className="border-b border-[#BCCABC]/70 bg-white px-4 py-3 lg:hidden">
            <nav className="space-y-1">
              {NAV_ITEMS.map(({ to, label, icon: Icon }) => (
                <NavLink
                  key={to}
                  to={to}
                  onClick={() => setMobileMenuOpen(false)}
                  className={({ isActive }) =>
                    `flex items-center gap-3 rounded-full px-4 py-2 text-sm font-medium ${
                      isActive
                        ? 'bg-[#0CA656] text-white'
                        : 'text-[#3D4A3F] hover:bg-[#EEF6EB]'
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
                className="mt-2 flex w-full items-center gap-3 rounded-full px-4 py-2 text-sm font-medium text-[#BA1A1A] hover:bg-red-50"
              >
                <LogOut className="h-4 w-4" />
                <span>Đăng xuất</span>
              </button>
            </nav>
          </div>
        )}

        <main className="min-w-0 flex-1 p-3 sm:p-4">
          <ReleaseRefreshContext.Provider value={releaseRefreshValue}>
            <Outlet />
          </ReleaseRefreshContext.Provider>
        </main>
      </div>
    </div>
  );
}
