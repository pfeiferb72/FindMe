import type { ReactNode } from 'react';
import { Link } from 'react-router-dom';
import { OperatorCredit } from '../../components/OperatorCredit';
import { LangSwitch } from '../../components/ui';
import { useI18n } from '../../lib/i18n';
import { usePublicConfig } from '../../lib/config';

/**
 * Schlanker Rahmen der öffentlichen Seiten – ohne Tracker, ohne externe Ressourcen (SEC16).
 * Mit {@code type} zeigt die Seite eines konkreten Codes FindMe bzw. ContactMe, sonst beide Marken.
 */
export function FinderLayout({ children, type }: { children: ReactNode; type?: string }) {
  const { t, lang } = useI18n();
  const config = usePublicConfig();
  const contact = type === 'CONTACTME';
  return (
    <div className={`finder ${contact ? 'contact' : ''}`}>
      <a href="#main" className="skip-link">Zum Inhalt</a>
      <header>
        <Link to="/" className={`logo ${contact ? 'contact' : ''}`}>{type === 'CONTACTME' ? 'ContactMe' : type === 'FINDME' ? 'FindMe' : t('app.name')}</Link>
        <LangSwitch languages={config?.languages} />
      </header>
      <main id="main" className="container narrow">
        {config?.maintenance && <div className="alert warn">{config.maintenanceMessage}</div>}
        {children}
      </main>
      <footer>
        <p>{config?.footer?.[lang] ?? t('app.claim')}</p>
        <p>
          <Link to="/privacy">{t('common.privacy')}</Link> · <Link to="/imprint">{t('common.imprint')}</Link>
        </p>
        <OperatorCredit />
      </footer>
    </div>
  );
}
