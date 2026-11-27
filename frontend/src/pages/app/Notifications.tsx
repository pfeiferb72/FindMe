import { Link } from 'react-router-dom';
import { api } from '../../api/client';
import type { Notification } from '../../api/types';
import { Loading, useAsync } from '../../components/ui';
import { formatDateTime } from '../../lib/format';
import { useI18n } from '../../lib/i18n';

export default function Notifications() {
  const { t, lang } = useI18n();
  const list = useAsync(() => api<Notification[]>('/api/notifications'), []);
  const read = async (n: Notification) => {
    if (!n.readAt) {
      await api(`/api/notifications/${n.id}/read`, { method: 'POST' }).catch(() => undefined);
    }
  };
  return (
    <div className="card">
      <div className="row between">
        <h1>{t('notif.title')}</h1>
        <button type="button" className="btn ghost small" onClick={async () => { await api('/api/notifications/read-all', { method: 'POST' }); list.reload(); }}>{t('notif.readAll')}</button>
      </div>
      {!list.data ? <Loading /> : list.data.length === 0 ? <p className="muted">{t('notif.empty')}</p> : (
        <ul className="list">
          {list.data.map((n) => (
            <li key={n.id} style={{ fontWeight: n.readAt ? 400 : 700 }}>
              <span>
                {n.link ? <Link to={n.link} onClick={() => read(n)}>{n.title}</Link> : n.title}
                {n.body && <div className="small muted" style={{ fontWeight: 400 }}>{n.body}</div>}
              </span>
              <span className="small muted" style={{ fontWeight: 400 }}>{formatDateTime(n.createdAt, lang)}</span>
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}
