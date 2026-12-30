import { Navigate, Route, Routes, useLocation } from 'react-router-dom';
import type { AdminApiClient } from './api/client';
import { AdminLayout } from './components/AdminLayout';
import { ApiProvider } from './context/ApiContext';
import { AuthProvider, useAuth } from './context/AuthContext';
import { DirectionEditorPage } from './pages/DirectionEditorPage';
import { LoginPage } from './pages/LoginPage';
import { ReleasesPage } from './pages/ReleasesPage';
import { RoutesPage } from './pages/RoutesPage';
import { StopsPage } from './pages/StopsPage';

function ProtectedShell() {
  const { status } = useAuth();
  const location = useLocation();

  if (status === 'checking') {
    return (
      <div className="flex min-h-screen items-center justify-center bg-[#F4FAF6] text-sm font-medium text-slate-600">
        Đang kiểm tra phiên đăng nhập...
      </div>
    );
  }

  if (status === 'unauthenticated') {
    return (
      <Navigate
        to="/login"
        replace
        state={{ from: `${location.pathname}${location.search}` }}
      />
    );
  }

  return <AdminLayout />;
}

export interface AppRoutesProps {
  apiClient?: AdminApiClient;
}

export function App({ apiClient }: AppRoutesProps) {
  return (
    <ApiProvider client={apiClient}>
      <AuthProvider>
        <Routes>
          <Route path="/login" element={<LoginPage />} />
          <Route element={<ProtectedShell />}>
            <Route index element={<Navigate to="/routes" replace />} />
            <Route path="/routes" element={<RoutesPage />} />
            <Route path="/stops" element={<StopsPage />} />
            <Route path="/directions" element={<DirectionEditorPage />} />
            <Route path="/releases" element={<ReleasesPage />} />
          </Route>
          <Route path="*" element={<Navigate to="/routes" replace />} />
        </Routes>
      </AuthProvider>
    </ApiProvider>
  );
}

export default App;
