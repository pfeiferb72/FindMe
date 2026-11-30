import { useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { api, errorMessage } from '../../api/client';
import type { ConversationSummary, ConversationView, Profile } from '../../api/types';
import { ChatView } from '../../components/ChatView';
import { Alert, Loading, useAsync } from '../../components/ui';
import { formatChatTime, formatDateTime } from '../../lib/format';
import { useI18n } from '../../lib/i18n';

export function ConversationList() {
  const { t, lang } = useI18n();
  const [status, setStatus] = useState('OPEN');
  const list = useAsync(() => api<ConversationSummary[]>(`/api/conversations?status=${status}`), [status]);
  return (
    <div className="card">
      <div className="row between">
        <h1>{t('conv.title')}</h1>
        <div className="row" role="group" aria-label={t('common.status')}>
          {['OPEN', 'CLOSED', 'ALL'].map((s) => (
            <button key={s} type="button" className={`btn small ${status === s ? '' : 'ghost'}`} aria-pressed={status === s} onClick={() => setStatus(s)}>
              {t(s === 'OPEN' ? 'common.open' : s === 'CLOSED' ? 'common.closed' : 'common.all')}
            </button>
          ))}
        </div>
      </div>
      {list.error ? <Alert kind="error">{errorMessage(list.error)}</Alert> : null}
      {!list.data ? <Loading /> : list.data.length === 0 ? <p className="muted">{t('conv.empty')}</p> : (
        <ul className="list">
          {list.data.map((c) => (
            <li key={c.id}>
              <span>
                <Link className="title" to={`/app/conversations/${c.id}`}>{c.itemName}</Link>
                {c.itemType === 'CONTACTME' && <span className="muted small"> – ContactMe</span>}
                <div className="small muted">{c.lastSender === 'FINDER' ? `${t('chat.finder')}: ` : ''}{c.lastMessagePreview}</div>
              </span>
              <span className="small muted">{formatChatTime(c.lastActivityAt, lang)}{c.unread > 0 && <span className="badge">{c.unread}</span>}</span>
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}

export function ConversationPage() {
  const { id = '' } = useParams();
  const { t, lang } = useI18n();
  const conv = useAsync(() => api<ConversationView>(`/api/conversations/${id}`), [id]);
  const profile = useAsync(() => api<Profile>('/api/users/me'), []);
  if (conv.error) return <Alert kind="error">{errorMessage(conv.error)}</Alert>;
  if (!conv.data) return <Loading />;
  const c = conv.data;
  const p = profile.data;
  const name = p ? [p.firstName, p.lastName].filter(Boolean).join(' ') : undefined;
  return (
    <div className="card narrow" style={{ margin: '0 auto' }}>
      <p><Link to="/app/conversations">← {t('conv.title')}</Link></p>
      <h1 style={{ marginBottom: 4 }}>{c.itemType === 'CONTACTME' ? 'ContactMe' : 'FindMe'} – <Link to={`/app/items/${c.itemId}`}>{c.itemName}</Link></h1>
      <p className="muted small">{t('chat.title')} · {formatDateTime(c.createdAt, lang)}</p>
      <ChatView base={`/api/conversations/${c.id}`} viewer="OWNER" initial={c} reload={conv.reload}
        shareDefaults={{ name, email: p?.contactEmail ?? p?.email, phone: p?.phone }} />
    </div>
  );
}
