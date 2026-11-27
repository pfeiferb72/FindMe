import { useState } from 'react';
import { Link } from 'react-router-dom';
import { api, errorMessage } from '../../api/client';
import type { Item } from '../../api/types';
import { Alert, Loading, useAsync } from '../../components/ui';
import { useI18n } from '../../lib/i18n';

export default function ItemsList() {
  const { t } = useI18n();
  const items = useAsync(() => api<Item[]>('/api/items'), []);
  const [q, setQ] = useState('');
  if (items.error) return <Alert kind="error">{errorMessage(items.error)}</Alert>;
  if (!items.data) return <Loading />;
  const list = items.data.filter((i) => i.name.toLowerCase().includes(q.toLowerCase()));
  return (
    <div className="card">
      <div className="row between">
        <h1>{t('nav.items')}</h1>
        <Link className="btn" to="/app/items/new">{t('dash.new')}</Link>
      </div>
      <label className="visually-hidden" htmlFor="item-search">{t('common.search')}</label>
      <input id="item-search" type="search" placeholder={t('common.search')} value={q} onChange={(e) => setQ(e.target.value)} />
      {list.length === 0 ? <p className="muted" style={{ marginTop: 12 }}>{t('dash.empty')}</p> : (
        <ul className="list">
          {list.map((i) => (
            <li key={i.id}>
              <span>
                <Link className="title" to={`/app/items/${i.id}`}>{i.name}</Link>
                <span className={`chip ${i.itemType}`} style={{ marginLeft: 8 }}>{t('type.' + i.itemType)}</span>
                <div className="small muted">{i.qrCodes.filter((q) => q.status === 'ACTIVE').length} QR · {i.qrCodes.reduce((n, q) => n + q.scanCount, 0)} {t('item.scans')}</div>
              </span>
              <span>
                {i.unreadMessages > 0 && <span className="badge">{i.unreadMessages}</span>}{' '}
                <span className={`chip ${i.active ? i.lostStatus : 'DEACTIVATED'}`}>{i.active ? t('lost.' + i.lostStatus) : t('qr.DEACTIVATED')}</span>
              </span>
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}
