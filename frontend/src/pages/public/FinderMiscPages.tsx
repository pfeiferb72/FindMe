import { useEffect, useState, type FormEvent } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { api, errorMessage } from '../../api/client';
import { Alert, Field, Loading } from '../../components/ui';
import { formatDate } from '../../lib/format';
import { loadConversations } from '../../lib/finderStore';
import { useI18n } from '../../lib/i18n';
import { fetchAndSolve } from '../../lib/pow';
import { FinderLayout } from './FinderLayout';

/** Wiederherstellung des Finder-Zugangs per bestätigter E-Mail-Adresse. */
export function FinderRecoverPage() {
  const { t } = useI18n();
  const [email, setEmail] = useState('');
  const [website, setWebsite] = useState('');
  const [done, setDone] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  const submit = async (e: FormEvent) => {
    e.preventDefault();
    setBusy(true);
    setError('');
    try {
      const pow = await fetchAndSolve();
      await api('/api/public/finder-recover', { method: 'POST', body: { email, website, ...pow } });
      setDone(true);
    } catch (err) {
      setError(errorMessage(err));
    } finally {
      setBusy(false);
    }
  };

  return (
    <FinderLayout>
      <div className="card">
        <h1>{t('recover.title')}</h1>
        {done ? <Alert kind="ok">{t('recover.done')}</Alert> : (
          <form onSubmit={submit}>
            <p className="muted">{t('recover.text')}</p>
            <Alert kind="error">{error}</Alert>
            <Field label={t('common.email')}>{(id) => <input id={id} type="email" required value={email} onChange={(e) => setEmail(e.target.value)} />}</Field>
            <div className="honeypot" aria-hidden="true"><input tabIndex={-1} value={website} onChange={(e) => setWebsite(e.target.value)} autoComplete="off" /></div>
            <button className="btn" type="submit" disabled={busy}>{busy ? t('common.securityCheck') : t('common.send')}</button>
          </form>
        )}
      </div>
    </FinderLayout>
  );
}

export function FinderVerifyPage() {
  const { t } = useI18n();
  const [params] = useSearchParams();
  const [status, setStatus] = useState<'loading' | 'ok' | 'error'>('loading');
  const [error, setError] = useState('');
  useEffect(() => {
    api('/api/public/finder-email/verify', { method: 'POST', body: { token: params.get('token') ?? '' } })
      .then(() => setStatus('ok'))
      .catch((e) => { setStatus('error'); setError(errorMessage(e)); });
  }, [params]);
  return (
    <FinderLayout>
      <div className="card">
        {status === 'loading' && <Loading />}
        {status === 'ok' && <Alert kind="ok">{t('verifyFinder.done')}</Alert>}
        {status === 'error' && <Alert kind="error">{error}</Alert>}
      </div>
    </FinderLayout>
  );
}

/** Auf diesem Gerät begonnene Konversationen. */
export function FinderHomePage() {
  const { t, lang } = useI18n();
  const list = loadConversations();
  return (
    <FinderLayout>
      <div className="card">
        <h1>{t('landing.myConversations')}</h1>
        {list.length === 0 ? <p className="muted">{t('conv.empty')}</p> : (
          <ul className="list">
            {list.map((c) => (
              <li key={c.publicId}>
                <Link className="title" to={`/c/${c.publicId}`}>{c.itemType === 'CONTACTME' ? 'ContactMe' : 'FindMe'}{c.itemName ? ` – ${c.itemName}` : ''}</Link>
                <span className="muted small">{formatDate(c.createdAt, lang)}</span>
              </li>
            ))}
          </ul>
        )}
        <p style={{ marginTop: 16 }}><Link to="/finder/recover">{t('resume.recover')}</Link></p>
      </div>
    </FinderLayout>
  );
}

/** Öffentliche Texte (Datenschutzerklärung, Impressum) aus der Systemkonfiguration. */
export function TextPage({ textKey, title }: { textKey: string; title: string }) {
  const { lang } = useI18n();
  const [text, setText] = useState<string>();
  const [missing, setMissing] = useState(false);
  useEffect(() => {
    api<{ text: string }>(`/api/public/texts/${textKey}?lang=${lang}`)
      .then((r) => setText(r.text))
      .catch(() => setMissing(true));
  }, [textKey, lang]);
  return (
    <FinderLayout>
      <div className="card">
        <h1>{title}</h1>
        {missing ? <p className="muted">Der Text wurde vom Betreiber noch nicht hinterlegt (Administration → Einstellungen → text.{textKey}.{lang}).</p>
          : text === undefined ? <Loading /> : <div style={{ whiteSpace: 'pre-wrap' }}>{text}</div>}
      </div>
    </FinderLayout>
  );
}
