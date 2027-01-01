import { useState, type FormEvent } from 'react';
import { Navigate, useLocation } from 'react-router-dom';
import { Eye, EyeOff, Lock } from 'lucide-react';
import { getApiErrorMessage, isApiError } from '../api/client';
import { TravelGoLogo } from '../components/TravelGoLogo';
import { FormField } from '../components/ui/FormField';
import { StatusBanner } from '../components/ui/StatusBanner';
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
      setError(
        isApiError(err) && err.status === 401
          ? err.message || 'Mật khẩu không đúng.'
          : getApiErrorMessage(err, 'Đăng nhập thất bại.'),
      );
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="flex min-h-screen flex-col items-center justify-center bg-surface px-4 py-12">
      <div className="w-full max-w-sm overflow-hidden rounded-3xl border border-outline/70 bg-white shadow-sm">
        <div className="tg-brand-gradient flex flex-col items-center px-6 py-7 text-center text-white">
          <div className="mb-3 flex h-14 w-14 items-center justify-center rounded-2xl border border-white/30 bg-white/15">
            <TravelGoLogo className="h-8 w-8" />
          </div>
          <h1 className="text-xl font-bold tracking-tight">TravelGo Admin CMS</h1>
        </div>

        <div className="p-6">
          {sessionNotice && !error && (
            <StatusBanner variant="warning" message={sessionNotice} className="mb-4" />
          )}

          {error && <StatusBanner variant="error" message={error} className="mb-4" />}

          <form onSubmit={handleSubmit} className="space-y-4">
            <FormField
              htmlFor="admin-password"
              label="Mật khẩu quản trị"
              labelClassName="mb-1.5 block text-xs font-semibold text-ink-muted"
            >
              <div className="relative">
                <Lock className="pointer-events-none absolute left-3.5 top-1/2 h-4 w-4 -translate-y-1/2 text-ink-subtle" />
                <input
                  id="admin-password"
                  name="password"
                  type={showPassword ? 'text' : 'password'}
                  autoComplete="current-password"
                  value={password}
                  onChange={(e) => setPassword(e.target.value)}
                  placeholder="Mật khẩu..."
                  className="w-full rounded-full border border-outline bg-surface-low/50 py-2.5 pl-10 pr-10 text-sm text-ink outline-none transition focus:border-brand focus:bg-white focus:ring-2 focus:ring-brand/20"
                />
                <button
                  type="button"
                  onClick={() => setShowPassword((prev) => !prev)}
                  aria-label={showPassword ? 'Ẩn mật khẩu' : 'Hiện mật khẩu'}
                  className="absolute right-3 top-1/2 -translate-y-1/2 rounded-full p-1 text-ink-subtle hover:text-ink"
                >
                  {showPassword ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}
                </button>
              </div>
            </FormField>

            <button
              type="submit"
              disabled={submitting}
              className="w-full rounded-full bg-brand px-4 py-2.5 text-sm font-semibold text-white transition-colors hover:bg-brand-hover disabled:cursor-not-allowed disabled:opacity-60"
            >
              {submitting ? 'Đang đăng nhập...' : 'Đăng nhập'}
            </button>
          </form>
        </div>
      </div>
    </div>
  );
}
