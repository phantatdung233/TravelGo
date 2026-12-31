import { useState, type FormEvent } from 'react';
import { Navigate, useLocation } from 'react-router-dom';
import { AlertCircle, Eye, EyeOff, Lock } from 'lucide-react';
import { isApiError } from '../api/client';
import { TravelGoLogo } from '../components/TravelGoLogo';
import { useAuth } from '../context/AuthContext';

export function LoginPage() {
  const { status, login, sessionNotice, clearSessionNotice } = useAuth();
  const location = useLocation();
  const [password, setPassword] = useState('');
  const [showPassword, setShowPassword] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);

  if (status === 'authenticated') {
    const from = (location.state as { from?: string } | null)?.from ?? '/routes';
    return <Navigate to={from} replace />;
  }

  const handleSubmit = async (event: FormEvent) => {
    event.preventDefault();
    if (!password.trim()) {
      setError('Nhập mật khẩu quản trị.');
      return;
    }

    setSubmitting(true);
    setError(null);
    clearSessionNotice();

    try {
      await login(password);
    } catch (err) {
      if (isApiError(err)) {
        setError(
          err.status === 401
            ? err.message || 'Mật khẩu không đúng.'
            : err.message,
        );
      } else {
        setError('Đăng nhập thất bại.');
      }
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="flex min-h-screen flex-col items-center justify-center bg-[#F4FCF1] px-4 py-12">
      <div className="w-full max-w-sm overflow-hidden rounded-3xl border border-[#BCCABC]/70 bg-white shadow-sm">
        <div className="tg-brand-gradient flex flex-col items-center px-6 py-7 text-center text-white">
          <div className="mb-3 flex h-14 w-14 items-center justify-center rounded-2xl border border-white/30 bg-white/15">
            <TravelGoLogo className="h-8 w-8" />
          </div>
          <h1 className="text-xl font-bold tracking-tight">TravelGo Admin CMS</h1>
        </div>

        <div className="p-6">
          {sessionNotice && !error && (
            <div
              role="status"
              className="mb-4 flex items-start gap-2 rounded-2xl border border-amber-200 bg-amber-50 px-3.5 py-2.5 text-sm text-amber-900"
            >
              <AlertCircle className="mt-0.5 h-4 w-4 shrink-0 text-amber-600" />
              <span>{sessionNotice}</span>
            </div>
          )}

          {error && (
            <div
              role="alert"
              className="mb-4 flex items-start gap-2 rounded-2xl border border-red-200 bg-red-50 px-3.5 py-2.5 text-sm text-[#BA1A1A]"
            >
              <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" />
              <span>{error}</span>
            </div>
          )}

          <form onSubmit={handleSubmit} className="space-y-4">
            <div>
              <label
                htmlFor="admin-password"
                className="mb-1.5 block text-xs font-semibold text-[#3D4A3F]"
              >
                Mật khẩu quản trị
              </label>
              <div className="relative">
                <Lock className="pointer-events-none absolute left-3.5 top-1/2 h-4 w-4 -translate-y-1/2 text-[#6D7B6E]" />
                <input
                  id="admin-password"
                  name="password"
                  type={showPassword ? 'text' : 'password'}
                  autoComplete="current-password"
                  value={password}
                  onChange={(e) => setPassword(e.target.value)}
                  placeholder="Mật khẩu..."
                  className="w-full rounded-full border border-[#BCCABC] bg-[#EEF6EB]/50 py-2.5 pl-10 pr-10 text-sm text-[#161D17] outline-none transition focus:border-[#0CA656] focus:bg-white focus:ring-2 focus:ring-[#0CA656]/20"
                />
                <button
                  type="button"
                  onClick={() => setShowPassword((prev) => !prev)}
                  aria-label={showPassword ? 'Ẩn mật khẩu' : 'Hiện mật khẩu'}
                  className="absolute right-3 top-1/2 -translate-y-1/2 rounded-full p-1 text-[#6D7B6E] hover:text-[#161D17]"
                >
                  {showPassword ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}
                </button>
              </div>
            </div>

            <button
              type="submit"
              disabled={submitting}
              className="w-full rounded-full bg-[#0CA656] px-4 py-2.5 text-sm font-semibold text-white transition-colors hover:bg-[#0A8F49] disabled:cursor-not-allowed disabled:opacity-60"
            >
              {submitting ? 'Đang đăng nhập...' : 'Đăng nhập'}
            </button>
          </form>
        </div>
      </div>
    </div>
  );
}
