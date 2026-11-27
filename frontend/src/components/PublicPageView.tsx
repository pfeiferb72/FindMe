import type { ReactNode } from 'react';
import type { PublicPage } from '../api/types';
import { useI18n } from '../lib/i18n';

/** Kopfbereich der öffentlichen Finder-Seite – auch als Vorschau im Benutzerportal (C10). */
export function PublicPageView({ page, photoUrl, children }: { page: PublicPage; photoUrl?: string; children?: ReactNode }) {
  const { t } = useI18n();
  const type = page.itemType ?? 'FINDME';
  return (
    <section className="hero" aria-labelledby="finder-title">
      {page.preview && <div className="alert info">{t('finder.preview')}</div>}
      <h1 id="finder-title">{t('finder.thanks.' + type)}</h1>
      {page.lostStatus === 'LOST' && <p><span className="chip LOST">{t('finder.lostBadge')}</span></p>}
      {page.lostStatus === 'RETURNED' && <p><span className="chip RETURNED">{t('finder.returnedBadge')}</span></p>}
      {page.hasPhoto && photoUrl && <img className="photo" src={photoUrl} alt={page.itemName ?? t('finder.photo')} />}
      {(page.itemName || page.category) && (
        <p>
          {page.itemName && <strong>{page.itemName}</strong>}
          {page.itemName && page.category && ' · '}
          {page.category && <span className="muted">{page.category}</span>}
        </p>
      )}
      {page.greeting && <p style={{ whiteSpace: 'pre-wrap' }}>{page.greeting}</p>}
      <p className="muted">{page.defaultGreeting ?? t('finder.protected')}</p>
      {page.description && <p className="small" style={{ whiteSpace: 'pre-wrap' }}>{page.description}</p>}
      {page.finderReward && <p><strong>{t('finder.reward')}:</strong> {page.finderReward}</p>}
      {children}
    </section>
  );
}
