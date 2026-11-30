import { useState } from 'react';
import { api, download, errorMessage } from '../../api/client';
import type { Item } from '../../api/types';
import { Alert, Checkbox, Field, Loading, useAsync } from '../../components/ui';
import { useI18n } from '../../lib/i18n';

/** Druck mehrerer QR-Codes auf A4 (C05–C07). */
export default function Labels() {
  const { t } = useI18n();
  const items = useAsync(() => api<Item[]>('/api/items'), []);
  const [selected, setSelected] = useState<number[]>([]);
  const [size, setSize] = useState('MEDIUM');
  const [copies, setCopies] = useState(1);
  const [error, setError] = useState('');
  if (!items.data) return <Loading />;
  const codes = items.data.flatMap((i) => i.qrCodes.filter((q) => q.status === 'ACTIVE').map((q) => ({ q, item: i })));
  const toggle = (id: number, on: boolean) => setSelected((s) => (on ? [...s, id] : s.filter((x) => x !== id)));
  const generate = async () => {
    setError('');
    try {
      await download('/api/qr/sheet', 'findme-etiketten-a4.pdf', { method: 'POST', body: { qrIds: selected, size, copies } });
    } catch (e) {
      setError(errorMessage(e));
    }
  };
  return (
    <div className="card">
      <h1>{t('labels.title')}</h1>
      <p className="muted">{t('labels.text')}</p>
      <Alert kind="error">{error}</Alert>
      <div className="row" style={{ marginBottom: 8 }}>
        <button type="button" className="btn ghost small" onClick={() => setSelected(codes.map((c) => c.q.id))}>{t('common.all')}</button>
        <button type="button" className="btn ghost small" onClick={() => setSelected([])}>{t('common.none')}</button>
      </div>
      {codes.map(({ q, item }) => (
        <Checkbox key={q.id} checked={selected.includes(q.id)} onChange={(v) => toggle(q.id, v)}>
          <strong>{item.name}</strong>{q.labelText && ` – ${q.labelText}`} <span className="muted small mono">…{q.token.slice(-6)}</span>
        </Checkbox>
      ))}
      <div className="grid two" style={{ marginTop: 12 }}>
        <Field label={t('item.labelSize')}>
          {(id) => <select id={id} value={size} onChange={(e) => setSize(e.target.value)}>{['SMALL', 'MEDIUM', 'LARGE'].map((s) => <option key={s} value={s}>{t('item.size.' + s)}</option>)}</select>}
        </Field>
        <Field label={t('labels.copies')}>
          {(id) => <input id={id} type="number" min={1} max={50} value={copies} onChange={(e) => setCopies(Math.max(1, Math.min(50, Number(e.target.value) || 1)))} />}
        </Field>
      </div>
      <button type="button" className="btn" disabled={selected.length === 0} onClick={generate}>{t('labels.generate')}</button>
    </div>
  );
}
