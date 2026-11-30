import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from 'react';
import { Navigate, useLocation } from 'react-router-dom';
import { api } from '../api/client';
import type { SessionInfo } from '../api/types';
import { useI18n, type Lang } from './i18n';

interface AuthValue {
  session: SessionInfo | null;
  loading: boolean;
  refresh: () => Promise<SessionInfo>;
  setSession: (s: SessionInfo) => void;
  logout: () => Promise<void>;
}

const AuthContext = createContext<AuthValue | null>(null);

export function AuthProvider({ children }: { children: ReactNode }) {
  const [session, setSessionState] = useState<SessionInfo | null>(null);
  const [loading, setLoading] = useState(true);
  const { setLang } = useI18n();

  const setSession = useCallback(
    (s: SessionInfo) => {
      setSessionState(s);
      if (s.authenticated && (s.language === 'de' || s.language === 'en')) {
        setLang(s.language as Lang);
      }
    },
    [setLang],
  );

  const refresh = useCallback(async () => {
    const s = await api<SessionInfo>('/api/auth/session');
    setSession(s);
    return s;
  }, [setSession]);

  useEffect(() => {
    refresh()
      .catch(() => setSessionState({ authenticated: false, roles: [], mfaVerified: false, adminMfaRequired: false }))
      .finally(() => setLoading(false));
  }, [refresh]);

  const logout = useCallback(async () => {
    await api('/api/auth/logout', { method: 'POST' }).catch(() => undefined);
    setSessionState({ authenticated: false, roles: [], mfaVerified: false, adminMfaRequired: false });
  }, []);

  const value = useMemo(() => ({ session, loading, refresh, setSession, logout }), [session, loading, refresh, setSession, logout]);
  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth(): AuthValue {
  const ctx = useContext(AuthContext);
  if (!ctx) {
    throw new Error('AuthProvider fehlt');
  }
  return ctx;
}

export function RequireAuth({ children, loginPath = '/login' }: { children: ReactNode; loginPath?: string }) {
  const { session, loading } = useAuth();
  const location = useLocation();
  const { t } = useI18n();
  if (loading) {
    return <p className="container muted">{t('common.loading')}</p>;
  }
  if (!session?.authenticated) {
    return <Navigate to={loginPath} replace state={{ from: location.pathname + location.search }} />;
  }
  return <>{children}</>;
}
