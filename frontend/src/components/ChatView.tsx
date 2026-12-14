import { useCallback, useEffect, useRef, useState, type FormEvent, type ReactNode } from 'react';
import { api, errorMessage } from '../api/client';
import type { ConversationView, Message } from '../api/types';
import { formatChatTime, osmLink } from '../lib/format';
import { useI18n } from '../lib/i18n';
import { ReportDialog, ShareDialog } from './dialogs';
import { Alert, ConfirmButton } from './ui';

const POLL_MS = 10_000;

interface Props {
  /** Basispfad, z. B. /api/conversations/12 oder /api/public/conversations/AbC… */
  base: string;
  viewer: 'OWNER' | 'FINDER';
  initial: ConversationView;
  reload: () => void;
  shareDefaults?: { name?: string; email?: string; phone?: string };
  extraActions?: ReactNode;
}

export function senderLabel(m: Message, viewer: 'OWNER' | 'FINDER', t: (k: string) => string): string {
  if (m.sender === 'SYSTEM') {
    return t('chat.system');
  }
  if (m.sender === viewer) {
    return t('chat.you');
  }
  return m.sender === 'FINDER' ? t('chat.finder') : t('chat.owner');
}

export function ChatView({ base, viewer, initial, reload, shareDefaults, extraActions }: Props) {
  const { t, lang } = useI18n();
  const [messages, setMessages] = useState<Message[]>(initial.messages);
  const [text, setText] = useState('');
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const [showShare, setShowShare] = useState(false);
  const [showReport, setShowReport] = useState<number | null | undefined>(undefined);
  const fileRef = useRef<HTMLInputElement>(null);
  const endRef = useRef<HTMLDivElement>(null);
  const lastId = messages.length ? messages[messages.length - 1].id : 0;

  useEffect(() => setMessages(initial.messages), [initial.messages]);

  const markRead = useCallback(() => {
    void api(`${base}/read`, { method: 'POST' }).catch(() => undefined);
  }, [base]);

  useEffect(() => {
    markRead();
  }, [markRead]);

  useEffect(() => {
    endRef.current?.scrollIntoView?.({ block: 'end' });
  }, [messages.length]);

  useEffect(() => {
    const timer = window.setInterval(async () => {
      if (document.hidden) {
        return;
      }
      try {
        const fresh = await api<Message[]>(`${base}/messages?after=${lastId}`);
        if (fresh.length) {
          setMessages((prev) => [...prev, ...fresh.filter((f) => !prev.some((p) => p.id === f.id))]);
          markRead();
          if (fresh.some((m) => m.sender === 'SYSTEM')) {
            reload();
          }
        }
      } catch {
        // Netzwerkfehler beim Polling ignorieren
      }
    }, POLL_MS);
    return () => window.clearInterval(timer);
  }, [base, lastId, markRead, reload]);

  const append = (m: Message) => setMessages((prev) => [...prev, m]);

  const send = async (e: FormEvent) => {
    e.preventDefault();
    if (!text.trim()) {
      return;
    }
    setBusy(true);
    setError('');
    try {
      append(await api<Message>(`${base}/messages`, { method: 'POST', body: { body: text } }));
      setText('');
    } catch (err) {
      setError(errorMessage(err));
    } finally {
      setBusy(false);
    }
  };

  const sendPhoto = async (file: File) => {
    setBusy(true);
    setError('');
    try {
      const form = new FormData();
      form.append('file', file);
      append(await api<Message>(`${base}/attachments`, { method: 'POST', body: form }));
    } catch (err) {
      setError(errorMessage(err));
    } finally {
      setBusy(false);
      if (fileRef.current) {
        fileRef.current.value = '';
      }
    }
  };

  const sendLocation = () => {
    if (!window.isSecureContext) {
      setError(t('finder.locationNeedsHttps'));
      return;
    }
    if (!navigator.geolocation) {
      setError(t('finder.locationDenied'));
      return;
    }
    navigator.geolocation.getCurrentPosition(
      async (pos) => {
        try {
          append(await api<Message>(`${base}/messages`, {
            method: 'POST',
            body: { latitude: pos.coords.latitude, longitude: pos.coords.longitude, accuracy: Math.round(pos.coords.accuracy) },
          }));
        } catch (err) {
          setError(errorMessage(err));
        }
      },
      () => setError(t('finder.locationDenied')),
      { enableHighAccuracy: true, timeout: 15_000 },
    );
  };

  const action = async (path: string) => {
    setError('');
    try {
      await api(`${base}/${path}`, { method: 'POST' });
      reload();
    } catch (err) {
      setError(errorMessage(err));
    }
  };

  const revoke = async (id: number) => {
    try {
      await api(`${base}/share/${id}`, { method: 'DELETE' });
      reload();
    } catch (err) {
      setError(errorMessage(err));
    }
  };

  return (
    <div>
      {initial.foundLocation && (
        <p className="small"><strong>{t('chat.foundAt')}:</strong> {initial.foundLocation}</p>
      )}

      {initial.shares.length > 0 && (
        <div className="share-box stack" aria-label={t('chat.share')}>
          {initial.shares.map((s) => (
            <div key={s.id}>
              <strong>{t('chat.shared.' + s.party)}</strong>
              <div>{s.name && <span>{s.name} · </span>}{s.email && <a href={`mailto:${s.email}`}>{s.email}</a>}{s.email && s.phone && ' · '}{s.phone && <a href={`tel:${s.phone.replace(/\s/g, '')}`}>{s.phone}</a>}</div>
              {s.own && initial.status === 'OPEN' && (
                <button type="button" className="linkbtn small" onClick={() => revoke(s.id)}>{t('chat.revoke')}</button>
              )}
            </div>
          ))}
        </div>
      )}

      <div className="chat" aria-live="polite" aria-label={t('chat.title')}>
        {messages.length === 0 && <p className="muted">{t('chat.empty')}</p>}
        {messages.map((m) => (
          <div key={m.id} className={`bubble-row ${m.sender === 'SYSTEM' ? 'system' : m.own ? 'own' : ''}`}>
            <div className="meta">{senderLabel(m, viewer, t)} · {formatChatTime(m.createdAt, lang)}</div>
            <div className="bubble">
              {m.body}
              {m.latitude !== undefined && m.longitude !== undefined && m.latitude !== null && m.longitude !== null && (
                <div>📍 <a href={osmLink(m.latitude, m.longitude)} target="_blank" rel="noopener noreferrer">{t('chat.onMap')}</a>{m.accuracy ? ` (±${m.accuracy} m)` : ''}</div>
              )}
              {m.attachmentIds.map((a) => (
                <a key={a} href={`${base}/attachments/${a}`} target="_blank" rel="noopener noreferrer">
                  <img src={`${base}/attachments/${a}`} alt={t('finder.photo')} loading="lazy" />
                </a>
              ))}
            </div>
            {!m.own && m.sender !== 'SYSTEM' && (
              <button type="button" className="linkbtn small meta" onClick={() => setShowReport(m.id)}>{t('chat.report')}</button>
            )}
          </div>
        ))}
        <div ref={endRef} />
      </div>

      <Alert kind="error">{error}</Alert>

      {initial.canWrite ? (
        <>
          <form className="composer" onSubmit={send}>
            <label className="visually-hidden" htmlFor="composer">{t('chat.write')}</label>
            <textarea id="composer" placeholder={t('chat.write')} value={text} onChange={(e) => setText(e.target.value)} maxLength={2000}
              onKeyDown={(e) => { if (e.key === 'Enter' && (e.ctrlKey || e.metaKey)) { void send(e); } }} />
            <button className="btn" type="submit" disabled={busy || !text.trim()}>{t('common.send')}</button>
          </form>
          <div className="row" style={{ marginTop: 10 }}>
            <input ref={fileRef} type="file" accept="image/jpeg,image/png" className="visually-hidden" id="chat-file"
              onChange={(e) => e.target.files?.[0] && sendPhoto(e.target.files[0])} />
            <label htmlFor="chat-file" className="btn ghost small" style={{ marginBottom: 0 }}>📷 {t('chat.attach')}</label>
            <button type="button" className="btn ghost small" onClick={sendLocation}>📍 {t('chat.location')}</button>
            <button type="button" className="btn secondary small" onClick={() => setShowShare(true)}>🔒 {t('chat.share')}</button>
          </div>
        </>
      ) : (
        <Alert kind="info">{initial.status === 'CLOSED' ? t('chat.closedInfo') : t('chat.blockedInfo')}</Alert>
      )}

      <div className="row" style={{ marginTop: 16 }}>
        {initial.status === 'OPEN' && (
          <>
            <ConfirmButton question={t('chat.closeConfirm')} onConfirm={() => action('close')}>{t('chat.close')}</ConfirmButton>
            <ConfirmButton question={t('chat.blockConfirm')} onConfirm={() => action('block')}>{t('chat.block')}</ConfirmButton>
          </>
        )}
        <button type="button" className="btn ghost small" onClick={() => setShowReport(null)}>{t('chat.report')}</button>
        {extraActions}
      </div>

      {showShare && (
        <ShareDialog endpoint={`${base}/share`} defaults={shareDefaults} onClose={() => setShowShare(false)}
          onDone={() => { setShowShare(false); reload(); }} />
      )}
      {showReport !== undefined && (
        <ReportDialog endpoint={`${base}/report`} extra={showReport ? { messageId: showReport } : undefined}
          onClose={() => setShowReport(undefined)} />
      )}
    </div>
  );
}
