import { Link } from 'react-router-dom';
import { api, errorMessage } from '../../api/client';
import type { ConversationSummary, Item } from '../../api/types';
import { Alert, Loading, useAsync } from '../../components/ui';
import { formatChatTime } from '../../lib/format';
import { useI18n } from '../../lib/i18n';

export default function Dashboard() {
  const { t, lang } = useI18n();
  const items = useAsync(() => api<Item[]>('/api/items'), []);
  const conversations = useAsync(() => api<ConversationSummary[]>('/api/conversations?status=ALL'), []);
  if (items.error) return <Alert kind="error">{errorMessage(items.error)}</Alert>;
  if (!items.data) return <Loading />;
  const list = items.data;
  const unread = list.reduce((n, i) => n + i.unreadMessages, 0);
  const tiles: [number, string][] = [
    [list.length, 'dash.items'],
    [unread, 'dash.newMessages'],
    [list.filter((i) => i.lostStatus === 'LOST').length, 'dash.lost'],
    [list.filter((i) => i.lostStatus === 'RETURNED').length, 'dash.returned'],
  ];
  return (
    <>
      <h1>{t('dash.title')}</h1>
      <div className="grid tiles" style={{ marginBottom: 16 }}>
        {tiles.map(([n, k]) => <div className="tile" key={k}><div className="num">{n}</div><div className="lbl">{t(k)}</div></div>)}
      </div>
      <div className="grid two">
        <div className="card">
          <div className="row between">
            <h2>{t('dash.myItems')}</h2>
            <Link className="btn small" to="/app/items/new">{t('dash.new')}</Link>
          </div>
          {list.length === 0 ? <p className="muted">{t('dash.empty')}</p> : (
            <ul className="list">
              {list.map((i) => (
                <li key={i.id}>
                  <span>
                    <Link className="title" to={`/app/items/${i.id}`}>{i.name}</Link>
                    {i.itemType === 'CONTACTME' && <span className="muted small"> – ContactMe</span>}
                    {i.unreadMessages > 0 && <span className="badge">{i.unreadMessages}</span>}
                  </span>
                  <span className={`chip ${i.active ? i.lostStatus : 'DEACTIVATED'}`}>{i.active ? t('lost.' + i.lostStatus) : t('qr.DEACTIVATED')}</span>
                </li>
              ))}
            </ul>
          )}
          <p style={{ marginTop: 12 }}><Link to="/app/activate">{t('dash.activate')}</Link></p>
        </div>
        <div className="card">
          <h2>{t('dash.recent')}</h2>
          {!conversations.data ? <Loading /> : conversations.data.length === 0 ? <p className="muted">{t('conv.empty')}</p> : (
            <ul className="list">
              {conversations.data.slice(0, 6).map((c) => (
                <li key={c.id}>
                  <span>
                    <Link className="title" to={`/app/conversations/${c.id}`}>{c.itemName}</Link>
                    <div className="small muted">{c.lastMessagePreview}</div>
                  </span>
                  <span className="small muted">{formatChatTime(c.lastActivityAt, lang)}{c.unread > 0 && <span className="badge">{c.unread}</span>}</span>
                </li>
              ))}
            </ul>
          )}
        </div>
      </div>
    </>
  );
}
