import { Link } from 'react-router-dom';
import { api } from '../../api/client';
import type { Plan } from '../../api/types';
import { useAsync } from '../../components/ui';
import { formatPrice } from '../../lib/format';
import { useAuth } from '../../lib/auth';
import { loadConversations } from '../../lib/finderStore';
import { useI18n } from '../../lib/i18n';
import { FinderLayout } from './FinderLayout';

export default function LandingPage() {
  const { t, lang } = useI18n();
  const { session } = useAuth();
  const plans = useAsync(() => api<Plan[]>('/api/plans'), []);
  const hasFinderConversations = loadConversations().length > 0;
  return (
    <FinderLayout>
      <div className="card">
        <h1>{t('landing.title')}</h1>
        <p>{t('landing.text')}</p>
        <div className="row">
          {session?.authenticated ? (
            <Link className="btn" to="/app">{t('nav.dashboard')}</Link>
          ) : (
            <>
              <Link className="btn" to="/register">{t('landing.register')}</Link>
              <Link className="btn secondary" to="/login">{t('landing.login')}</Link>
            </>
          )}
        </div>
        {hasFinderConversations && <p style={{ marginTop: 12 }}><Link to="/finder">{t('landing.myConversations')}</Link></p>}
      </div>
      <div className="grid two">
        {[1, 2, 3, 4].map((i) => (
          <div className="card flat" key={i}>
            <h3>{t(`landing.f${i}`)}</h3>
            <p className="muted">{t(`landing.f${i}t`)}</p>
          </div>
        ))}
      </div>
      {plans.data && plans.data.length > 0 && (
        <div className="card">
          <h2>{t('landing.plans')}</h2>
          <div className="grid two">
            {plans.data.map((p) => (
              <div key={p.code} className="tile">
                <h3>{p.name}</h3>
                <div className="num">{p.billingPeriod === 'CUSTOM' ? '–' : formatPrice(p.priceCents, p.currency, lang)}</div>
                <ul className="small" style={{ textAlign: 'left' }}>
                  <li>{p.maxItems} {t('nav.items')}</li>
                  {p.features.map((f) => <li key={f}>{f}</li>)}
                </ul>
              </div>
            ))}
          </div>
        </div>
      )}
      <p className="center muted">{t('app.claim2')}</p>
    </FinderLayout>
  );
}
