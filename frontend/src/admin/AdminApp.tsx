import type { ReactNode } from 'react';
import { BrowserRouter, Navigate, NavLink, Outlet, Route, Routes, useNavigate } from 'react-router-dom';
import { OperatorCredit } from '../components/OperatorCredit';
import { Alert, Loading } from '../components/ui';
import { AuthProvider, useAuth } from '../lib/auth';
import { I18nProvider } from '../lib/i18n';
import { LoginForm } from '../pages/auth/LoginForm';
import AdminDashboard from './pages/AdminDashboard';
import { CategoriesPage, PlansPage } from './pages/CatalogPages';
import { ItemsPage, QrPage, StockPage } from './pages/ContentPages';
import { ReportDetailPage, ReportsPage } from './pages/ReportPages';
import { AuditPage, SecurityEventsPage, SettingsPage, SystemMessagePage, TemplatesPage } from './pages/SystemPages';
import { UserDetailPage, UsersPage } from './pages/UserPages';

function useRoles() {
  const { session } = useAuth();
  const roles = session?.roles ?? [];
  const mfa = session?.mfaVerified ?? false;
  return { isAdmin: mfa && roles.includes('ADMIN'), isModerator: mfa && (roles.includes('MODERATOR') || roles.includes('ADMIN')) };
}

function AdminLogin() {
  const { setSession } = useAuth();
  const navigate = useNavigate();
  return (
    <main className="container narrow">
      <div className="card" style={{ marginTop: 40 }}>
        <h1>FindMe &amp; ContactMe Administration</h1>
        <p className="muted small">Zugang nur für berechtigte Betreiberinnen und Betreiber. Zwei-Faktor-Authentifizierung ist verpflichtend.</p>
        <LoginForm onSuccess={(s) => { setSession(s); navigate('/', { replace: true }); }} />
        <OperatorCredit compact />
      </div>
    </main>
  );
}

function AdminGuard() {
  const { session, loading, logout } = useAuth();
  const { isModerator } = useRoles();
  if (loading) return <Loading />;
  if (!session?.authenticated) return <AdminLogin />;
  if (session.adminMfaRequired) {
    return (
      <main className="container narrow">
        <div className="card" style={{ marginTop: 40 }}>
          <h1>Zwei-Faktor-Authentifizierung erforderlich</h1>
          <Alert kind="warn">Administrationsrechte werden erst nach einer Anmeldung mit Zwei-Faktor-Authentifizierung wirksam (SEC07).</Alert>
          <ol>
            <li>Öffne die <a href="/app/settings">Einstellungen im Benutzerportal</a> und richte die Zwei-Faktor-Authentifizierung ein.</li>
            <li>Melde dich ab und hier erneut mit Code an.</li>
          </ol>
          <button type="button" className="btn" onClick={() => void logout()}>Abmelden</button>
        </div>
      </main>
    );
  }
  if (!isModerator) {
    return (
      <main className="container narrow">
        <div className="card" style={{ marginTop: 40 }}>
          <Alert kind="error">Dieses Konto hat keine Administrationsrechte.</Alert>
          <button type="button" className="btn" onClick={() => void logout()}>Abmelden</button>
        </div>
      </main>
    );
  }
  return <AdminLayout />;
}

function AdminLayout() {
  const { isAdmin } = useRoles();
  const { session, logout } = useAuth();
  const links: [string, string, boolean][] = [
    ['/', 'Dashboard', true],
    ['/users', 'Benutzer', true],
    ['/items', 'Gegenstände', true],
    ['/qr', 'QR-Codes', true],
    ['/stock', 'Vorratscodes', true],
    ['/reports', 'Missbrauchsmeldungen', false],
    ['/plans', 'Tarife und Abonnements', true],
    ['/categories', 'Kategorien', true],
    ['/settings', 'Systemkonfiguration', true],
    ['/templates', 'E-Mail-Vorlagen', true],
    ['/system-message', 'Systemnachricht', true],
    ['/audit', 'Protokoll (Admin)', true],
    ['/security', 'Sicherheitsereignisse', true],
  ];
  return (
    <div className="admin-layout">
      <nav className="admin-nav" aria-label="Administration">
        <span className="logo">FindMe &amp; ContactMe<br /><span className="small">Administration</span></span>
        {links.filter(([, , adminOnly]) => isAdmin || !adminOnly).map(([to, label]) => (
          <NavLink key={to} to={to} end={to === '/'} className={({ isActive }) => (isActive ? 'active' : '')}>{label}</NavLink>
        ))}
        <div style={{ marginTop: 16 }} className="small">
          <div className="muted" style={{ color: '#9ca3af' }}>{session?.email}</div>
          <button type="button" className="btn ghost small" style={{ color: '#e5e7eb', marginTop: 8 }} onClick={() => void logout()}>Abmelden</button>
        </div>
        <OperatorCredit compact dark />
      </nav>
      <main className="admin-main" id="main">
        <Outlet />
      </main>
    </div>
  );
}

function AdminOnly({ children }: { children: ReactNode }) {
  const { isAdmin } = useRoles();
  return isAdmin ? <>{children}</> : <Navigate to="/reports" replace />;
}

export function AdminApp() {
  return (
    <I18nProvider initial="de">
      <AuthProvider>
        <BrowserRouter basename="/admin">
          <Routes>
            <Route element={<AdminGuard />}>
              <Route index element={<AdminOnly><AdminDashboard /></AdminOnly>} />
              <Route path="users" element={<AdminOnly><UsersPage /></AdminOnly>} />
              <Route path="users/:id" element={<AdminOnly><UserDetailPage /></AdminOnly>} />
              <Route path="items" element={<AdminOnly><ItemsPage /></AdminOnly>} />
              <Route path="qr" element={<AdminOnly><QrPage /></AdminOnly>} />
              <Route path="stock" element={<AdminOnly><StockPage /></AdminOnly>} />
              <Route path="reports" element={<ReportsPage />} />
              <Route path="reports/:id" element={<ReportDetailPage />} />
              <Route path="plans" element={<AdminOnly><PlansPage /></AdminOnly>} />
              <Route path="categories" element={<AdminOnly><CategoriesPage /></AdminOnly>} />
              <Route path="settings" element={<AdminOnly><SettingsPage /></AdminOnly>} />
              <Route path="templates" element={<AdminOnly><TemplatesPage /></AdminOnly>} />
              <Route path="system-message" element={<AdminOnly><SystemMessagePage /></AdminOnly>} />
              <Route path="audit" element={<AdminOnly><AuditPage /></AdminOnly>} />
              <Route path="security" element={<AdminOnly><SecurityEventsPage /></AdminOnly>} />
              <Route path="*" element={<Navigate to="/" replace />} />
            </Route>
          </Routes>
        </BrowserRouter>
      </AuthProvider>
    </I18nProvider>
  );
}
