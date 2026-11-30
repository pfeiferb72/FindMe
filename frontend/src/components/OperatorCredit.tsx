import { useI18n } from '../lib/i18n';

/** Betreiberhinweis mit Logo und Link (HNP DataTech Consulting GmbH). Das Logo liegt unter /brand/. */
export const OPERATOR = {
  name: 'HNP DataTech Consulting GmbH',
  url: 'https://hnp-datatech.at',
  logo: '/brand/hnp-datatech-logo.png',
};

export function OperatorCredit({ compact = false, dark = false }: { compact?: boolean; dark?: boolean }) {
  const { t } = useI18n();
  return (
    <div className={`operator ${compact ? 'compact' : ''} ${dark ? 'dark' : ''}`}>
      <span className="operator-label">{t('operator.by')}</span>
      <a href={OPERATOR.url} target="_blank" rel="noopener noreferrer" className="operator-link">
        <img src={OPERATOR.logo} alt={OPERATOR.name} className="operator-logo" />
      </a>
    </div>
  );
}
