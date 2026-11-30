import { useState, type FormEvent } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { api, errorMessage } from '../../api/client';
import type { Item } from '../../api/types';
import { Alert, Field, Loading, useAsync } from '../../components/ui';
import { useI18n } from '../../lib/i18n';

/** Aktivierung vorgedruckter Codes mit separatem Aktivierungsschlüssel (Kap. 7.2, T19). */
export default function Activate() {
  const { t } = useI18n();
  const [params] = useSearchParams();
  const items = useAsync(() => api<Item[]>('/api/items'), []);
  const [token, setToken] = useState(params.get('token') ?? '');
  const [key, setKey] = useState('');
  const [itemId, setItemId] = useState<number | ''>('');
  const [error, setError] = useState('');
  const [done, setDone] = useState(false);

  const submit = async (e: FormEvent) => {
    e.preventDefault();
    setError('');
    const cleanToken = token.includes('/f/') ? token.substring(token.lastIndexOf('/f/') + 3).trim() : token.trim();
    try {
      await api('/api/qr/activate', { method: 'POST', body: { token: cleanToken, activationKey: key, itemId } });
      setDone(true);
    } catch (err) {
      setError(errorMessage(err));
    }
  };

  if (!items.data) return <Loading />;
  return (
    <div className="card narrow" style={{ margin: '0 auto' }}>
      <h1>{t('activate.title')}</h1>
      {done ? (
        <>
          <Alert kind="ok">{t('activate.done')}</Alert>
          {itemId && <Link className="btn" to={`/app/items/${itemId}`}>{t('nav.items')}</Link>}
        </>
      ) : items.data.length === 0 ? (
        <Alert kind="info">{t('activate.needItem')} <Link to="/app/items/new">{t('item.new')}</Link></Alert>
      ) : (
        <form onSubmit={submit}>
          <p className="muted">{t('activate.text')}</p>
          <Alert kind="error">{error}</Alert>
          <Field label={t('activate.token')}>{(id) => <input id={id} type="text" required value={token} onChange={(e) => setToken(e.target.value)} className="mono" />}</Field>
          <Field label={t('activate.key')}>{(id) => <input id={id} type="text" required value={key} onChange={(e) => setKey(e.target.value)} placeholder="XXXX-XXXX-XXXX" autoComplete="off" className="mono" />}</Field>
          <Field label={t('activate.item')}>
            {(id) => (
              <select id={id} required value={itemId} onChange={(e) => setItemId(Number(e.target.value))}>
                <option value="">–</option>
                {items.data!.map((i) => <option key={i.id} value={i.id}>{i.name} ({t('type.' + i.itemType)})</option>)}
              </select>
            )}
          </Field>
          <button className="btn" type="submit">{t('activate.submit')}</button>
        </form>
      )}
    </div>
  );
}
