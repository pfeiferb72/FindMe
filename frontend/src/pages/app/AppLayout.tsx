import { useEffect, useState } from 'react';
import { NavLink, Outlet, useLocation, useNavigate } from 'react-router-dom';
import { api } from '../../api/client';
import { OperatorCredit } from '../../components/OperatorCredit';
import { LangSwitch } from '../../components/ui';
import { useAuth } from '../../lib/auth';
import { useI18n } from '../../lib/i18n';

export default function AppLayout() {
  const { t } = useI18n();
  const { logout, session } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const [unread, setUnread] = useState(0);

  useEffect(() => {
    let active = true;
    const load = () => api<{ count: number }>('/api/notifications/unread-count').then((r) => active && setUnread(r.count)).catch(() => undefined);
    void load();
    const timer = window.setInterval(load, 30_000);
    return () => { active = false; window.clearInterval(timer); };
  }, [location.pathname]);

  const links: [string, string][] = [
    ['/app', 'nav.dashboard'],
    ['/app/items', 'nav.items'],
    ['/app/conversations', 'nav.conversations'],
    ['/app/notifications', 'nav.notifications'],
    ['/app/labels', 'nav.labels'],
    ['/app/stats', 'nav.stats'],
    ['/app/settings', 'nav.settings'],
  ];

  return (
    <>
      <a href="#main" className="skip-link">Zum Inhalt</a>
      <div className="topbar">
        <div className="container">
          <NavLink to="/app" className="logo">{t('app.name')}</NavLink>
          <nav className="nav" aria-label="Hauptnavigation">
            {links.map(([to, key]) => (
              <NavLink key={to} to={to} end={to === '/app'} className={({ isActive }) => (isActive ? 'active' : '')}>
                {t(key)}
                {key === 'nav.notifications' && unread > 0 && <span className="badge" aria-label={`${unread} ungelesen`}>{unread}</span>}
              </NavLink>
            ))}
            {session?.roles.some((r) => r === 'ADMIN' || r === 'MODERATOR') && <a href="/admin/">Administration</a>}
          </nav>
          <LangSwitch />
          <button type="button" className="btn ghost small" onClick={async () => { await logout(); navigate('/'); }}>{t('common.logout')}</button>
        </div>
      </div>
      <main id="main" className="container">
        <Outlet />
      </main>
      <footer className="container app-footer">
        <OperatorCredit compact />
      </footer>
    </>
  );
}
