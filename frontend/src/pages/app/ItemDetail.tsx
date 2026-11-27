import { useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { api, download, errorMessage } from '../../api/client';
import type { ConversationSummary, Item, PublicPage, QrCode } from '../../api/types';
import { PublicPageView } from '../../components/PublicPageView';
import { Alert, BarChart, ConfirmButton, Loading, Modal, useAsync } from '../../components/ui';
import { formatChatTime, formatDateTime } from '../../lib/format';
import { useI18n } from '../../lib/i18n';

function QrCard({ qr, onChange }: { qr: QrCode; onChange: () => void }) {
  const { t, lang } = useI18n();
  const [size, setSize] = useState('MEDIUM');
  const [label, setLabel] = useState(qr.labelText ?? '');
  const [error, setError] = useState('');
  const [showStats, setShowStats] = useState(false);
  const stats = useAsync(() => (showStats ? api<{ daily: { date: string; scans: number }[] }>(`/api/qr/${qr.id}/stats?days=30`) : Promise.resolve(undefined)), [showStats, qr.id]);

  const run = async (fn: () => Promise<unknown>) => {
    setError('');
    try {
      await fn();
      onChange();
    } catch (e) {
      setError(errorMessage(e));
    }
  };
  const active = qr.status === 'ACTIVE';
  return (
    <div className="qr-card">
      <img src={`/api/qr/${qr.id}/png?size=280`} alt={`QR-Code ${qr.url}`} style={{ opacity: active ? 1 : 0.35 }} />
      <div>
        <div className="row between">
          <span className={`chip ${qr.status}`}>{t('qr.' + qr.status)}</span>
          <span className="small muted">{qr.scanCount} {t('item.scans')}{qr.lastScannedAt && ` · ${t('item.lastScan')}: ${formatDateTime(qr.lastScannedAt, lang)}`}</span>
        </div>
        <p className="mono small" style={{ marginTop: 8 }}>{qr.url}</p>
        <Alert kind="error">{error}</Alert>
        {qr.status !== 'REPLACED' && (
          <>
            <div className="row" style={{ marginBottom: 8 }}>
              <label className="visually-hidden" htmlFor={`label-${qr.id}`}>{t('item.qrLabel')}</label>
              <input id={`label-${qr.id}`} type="text" maxLength={60} placeholder={t('item.qrLabel')} value={label} onChange={(e) => setLabel(e.target.value)} style={{ flex: 1, minWidth: 160 }} />
              <button type="button" className="btn ghost small" onClick={() => run(() => api(`/api/qr/${qr.id}`, { method: 'PATCH', body: { label } }))}>{t('common.save')}</button>
            </div>
            <div className="row" style={{ marginBottom: 8 }}>
              <button type="button" className="btn secondary small" onClick={() => run(() => download(`/api/qr/${qr.id}/png?size=1200`, 'findme.png'))}>PNG</button>
              <button type="button" className="btn secondary small" onClick={() => run(() => download(`/api/qr/${qr.id}/svg`, 'findme.svg'))}>SVG</button>
              <label className="visually-hidden" htmlFor={`size-${qr.id}`}>{t('item.labelSize')}</label>
              <select id={`size-${qr.id}`} value={size} onChange={(e) => setSize(e.target.value)} style={{ width: 'auto' }}>
                {['SMALL', 'MEDIUM', 'LARGE'].map((s) => <option key={s} value={s}>{t('item.size.' + s)}</option>)}
              </select>
              <button type="button" className="btn secondary small" onClick={() => run(() => download(`/api/qr/${qr.id}/pdf?size=${size}`, 'findme-etikett.pdf'))}>PDF</button>
            </div>
            <div className="row">
              {active && <button type="button" className="btn ghost small" onClick={() => run(() => api(`/api/qr/${qr.id}/deactivate`, { method: 'POST' }))}>{t('item.deactivate')}</button>}
              {qr.status === 'DEACTIVATED' && <button type="button" className="btn ghost small" onClick={() => run(() => api(`/api/qr/${qr.id}/reactivate`, { method: 'POST' }))}>{t('item.reactivate')}</button>}
              <ConfirmButton question={t('item.replaceConfirm')} onConfirm={() => run(() => api(`/api/qr/${qr.id}/replace`, { method: 'POST' }))}>{t('item.replace')}</ConfirmButton>
              <button type="button" className="btn ghost small" onClick={() => setShowStats((s) => !s)} aria-expanded={showStats}>{t('nav.stats')}</button>
            </div>
          </>
        )}
        {showStats && stats.data && (
          <div style={{ marginTop: 12 }}>
            <h3>{t('item.scansChart')}</h3>
            <BarChart label={t('item.scansChart')} data={stats.data.daily.map((d) => ({ label: d.date.substring(8, 10) + '.', value: d.scans }))} />
          </div>
        )}
      </div>
    </div>
  );
}

export default function ItemDetail() {
  const { id = '' } = useParams();
  const { t, lang } = useI18n();
  const navigate = useNavigate();
  const item = useAsync(() => api<Item>(`/api/items/${id}`), [id]);
  const convs = useAsync(() => api<ConversationSummary[]>(`/api/conversations?status=ALL&itemId=${id}`), [id]);
  const [preview, setPreview] = useState<PublicPage | null>(null);
  const [error, setError] = useState('');
  const [photoVersion, setPhotoVersion] = useState(0);

  if (item.error) return <Alert kind="error">{errorMessage(item.error)}</Alert>;
  if (!item.data) return <Loading />;
  const i = item.data;

  const run = async (fn: () => Promise<unknown>) => {
    setError('');
    try {
      await fn();
      item.reload();
    } catch (e) {
      setError(errorMessage(e));
    }
  };

  const uploadPhoto = (file: File) => run(async () => {
    const form = new FormData();
    form.append('file', file);
    await api(`/api/items/${i.id}/photo`, { method: 'POST', body: form });
    setPhotoVersion((v) => v + 1);
  });

  return (
    <>
      <div className="row between">
        <h1>{i.name} <span className={`chip ${i.itemType}`}>{t('type.' + i.itemType)}</span></h1>
        <div className="row">
          <Link className="btn ghost small" to={`/app/items/${i.id}/edit`}>{t('common.edit')}</Link>
          <button type="button" className="btn ghost small" onClick={async () => setPreview(await api<PublicPage>(`/api/items/${i.id}/preview?lang=${lang}`))}>{t('item.preview')}</button>
          <ConfirmButton className="btn danger small" question={t('item.deleteConfirm')} onConfirm={() => run(async () => { await api(`/api/items/${i.id}`, { method: 'DELETE' }); navigate('/app/items'); })}>{t('common.delete')}</ConfirmButton>
        </div>
      </div>
      <Alert kind="error">{error}</Alert>
      {!i.active && <Alert kind="warn">{t('qr.DEACTIVATED')} – {t('item.active')}</Alert>}
      <div className="grid two">
        <div className="card">
          <h2>{t('common.status')}: <span className={`chip ${i.lostStatus}`}>{t('lost.' + i.lostStatus)}</span></h2>
          {i.itemType === 'FINDME' && (
            <div className="row">
              {i.lostStatus !== 'LOST' && <button type="button" className="btn danger small" onClick={() => run(() => api(`/api/items/${i.id}/status`, { method: 'POST', body: { status: 'LOST' } }))}>{t('item.markLost')}</button>}
              {i.lostStatus !== 'RETURNED' && <button type="button" className="btn small" onClick={() => run(() => api(`/api/items/${i.id}/status`, { method: 'POST', body: { status: 'RETURNED' } }))}>{t('item.markReturned')}</button>}
              {i.lostStatus !== 'NORMAL' && <button type="button" className="btn ghost small" onClick={() => run(() => api(`/api/items/${i.id}/status`, { method: 'POST', body: { status: 'NORMAL' } }))}>{t('item.markNormal')}</button>}
            </div>
          )}
          {i.lostSince && i.lostStatus === 'LOST' && <p className="small muted">{formatDateTime(i.lostSince, lang)}</p>}
          <dl className="small" style={{ marginTop: 12 }}>
            {i.description && <><dt><strong>{t('item.description')}</strong></dt><dd>{i.description}</dd></>}
            {i.serialNumber && <><dt><strong>{t('item.serial')}</strong></dt><dd className="mono">{i.serialNumber}</dd></>}
            {i.greetingText && <><dt><strong>{t('item.greeting')}</strong></dt><dd>{i.greetingText}</dd></>}
            {i.finderReward && <><dt><strong>{t('item.reward')}</strong></dt><dd>{i.finderReward}</dd></>}
          </dl>
        </div>
        <div className="card">
          <h2>{t('item.photo')}</h2>
          {i.hasPhoto && <img src={`/api/items/${i.id}/photo?v=${photoVersion}`} alt={i.name} style={{ maxHeight: 200, borderRadius: 8 }} />}
          <div className="row" style={{ marginTop: 8 }}>
            <input id="item-photo" type="file" accept="image/jpeg,image/png" className="visually-hidden" onChange={(e) => e.target.files?.[0] && uploadPhoto(e.target.files[0])} />
            <label htmlFor="item-photo" className="btn secondary small" style={{ marginBottom: 0 }}>{t('item.photoUpload')}</label>
            {i.hasPhoto && <button type="button" className="btn ghost small" onClick={() => run(() => api(`/api/items/${i.id}/photo`, { method: 'DELETE' }))}>{t('item.photoRemove')}</button>}
          </div>
          <p className="hint">{t('finder.photoHint')}</p>
        </div>
      </div>

      <div className="card">
        <div className="row between">
          <h2>{t('item.qrCodes')}</h2>
          <button type="button" className="btn small" onClick={() => run(() => api(`/api/items/${i.id}/qr`, { method: 'POST', body: {} }))}>{t('item.addQr')}</button>
        </div>
        {i.qrCodes.map((q) => <QrCard key={q.id} qr={q} onChange={item.reload} />)}
      </div>

      <div className="card">
        <h2>{t('item.conversations')}</h2>
        {!convs.data ? <Loading /> : convs.data.length === 0 ? <p className="muted">{t('conv.empty')}</p> : (
          <ul className="list">
            {convs.data.map((c) => (
              <li key={c.id}>
                <span><Link className="title" to={`/app/conversations/${c.id}`}>{c.lastMessagePreview ?? '…'}</Link></span>
                <span className="small muted">{formatChatTime(c.lastActivityAt, lang)} <span className={`chip ${c.status}`}>{t(c.status === 'OPEN' ? 'common.open' : 'common.closed')}</span>{c.unread > 0 && <span className="badge">{c.unread}</span>}</span>
              </li>
            ))}
          </ul>
        )}
      </div>

      {preview && (
        <Modal title={t('item.preview')} onClose={() => setPreview(null)}>
          <div className={`finder ${preview.itemType === 'CONTACTME' ? 'contact' : ''}`} style={{ minHeight: 0, padding: 12, borderRadius: 8 }}>
            <PublicPageView page={preview} photoUrl={`/api/items/${i.id}/photo`} />
          </div>
        </Modal>
      )}
    </>
  );
}
