import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useState,
  type ReactNode,
} from 'react';
import { useApiClient } from './ApiContext';

export type AuthStatus = 'checking' | 'authenticated' | 'unauthenticated';

export interface AuthContextValue {
  status: AuthStatus;
  sessionNotice: string | null;
  clearSessionNotice: () => void;
  login: (password: string) => Promise<void>;
  logout: () => Promise<void>;
}

const AuthContext = createContext<AuthContextValue | null>(null);

export function AuthProvider({ children }: { children: ReactNode }) {
  const api = useApiClient();
  const [status, setStatus] = useState<AuthStatus>('checking');
  const [sessionNotice, setSessionNotice] = useState<string | null>(null);

  useEffect(() => {
    let active = true;

    api.setUnauthorizedHandler(() => {
      if (!active) return;
      setSessionNotice('Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.');
      setStatus('unauthenticated');
    });

    api
      .checkAuth()
      .then((res) => {
        if (!active) return;
        setStatus(res.authenticated ? 'authenticated' : 'unauthenticated');
      })
      .catch(() => {
        if (!active) return;
        setStatus('unauthenticated');
      });

    return () => {
      active = false;
      api.setUnauthorizedHandler(null);
    };
  }, [api]);

  const clearSessionNotice = useCallback(() => {
    setSessionNotice(null);
  }, []);

  const login = useCallback(
    async (password: string) => {
      await api.login(password);
      setSessionNotice(null);
      setStatus('authenticated');
    },
    [api],
  );

  const logout = useCallback(async () => {
    try {
      await api.logout();
    } finally {
      setSessionNotice(null);
      setStatus('unauthenticated');
    }
  }, [api]);

  return (
    <AuthContext.Provider
      value={{
        status,
        sessionNotice,
        clearSessionNotice,
        login,
        logout,
      }}
    >
      {children}
    </AuthContext.Provider>
  );
}

export function useAuth(): AuthContextValue {
  const ctx = useContext(AuthContext);
  if (!ctx) {
    throw new Error('useAuth must be used inside AuthProvider');
  }
  return ctx;
}
