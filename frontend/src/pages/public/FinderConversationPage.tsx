import { useCallback, useEffect, useState, type FormEvent } from 'react';
import { Link, useLocation, useNavigate, useParams } from 'react-router-dom';
import { api, ApiError, errorMessage } from '../../api/client';
import type { ConversationView } from '../../api/types';
import { ChatView } from '../../components/ChatView';
import { Alert, ConfirmButton, CopyBox, Field, Loading } from '../../components/ui';
import { forgetConversation, rememberConversation } from '../../lib/finderStore';
import { useI18n } from '../../lib/i18n';
import { FinderLayout } from './FinderLayout';

interface NavState {
  justCreated?: boolean;
  resumeLink?: string;
  emailGiven?: boolean;
}

/** Konversation aus Sicht des Finders (Wiederaufruf über Cookie oder persönlichen Link). */
export default function FinderConversationPage() {
  const { publicId = '' } = useParams();
  const location = useLocation();
  const navigate = useNavigate();
  const { t } = useI18n();
  const state = (location.state ?? {}) as NavState;
  const [conv, setConv] = useState<ConversationView>();
  const [denied, setDenied] = useState(false);
  const [error, setError] = useState('');
  const [email, setEmail] = useState('');
  const [emailSent, setEmailSent] = useState(false);
  const base = `/api/public/conversations/${encodeURIComponent(publicId)}`;

  const load = useCallback(async () => {
    try {
      const hashToken = window.location.hash.length > 1 ? window.location.hash.substring(1) : '';
      let view: ConversationView;
      if (hashToken) {
        // Persönlicher Link: Token gegen HttpOnly-Cookie tauschen und aus der Adresszeile entfernen.
        view = await api<ConversationView>(`${base}/session`, { method: 'POST', body: { token: hashToken } });
        window.history.replaceState(window.history.state, '', window.location.pathname);
      } else {
        view = await api<ConversationView>(base);
      }
      setConv(view);
      setDenied(false);
      rememberConversation({ publicId, itemName: view.itemName, itemType: view.itemType, createdAt: view.createdAt });
    } catch (e) {
      if (e instanceof ApiError && (e.status === 403 || e.status === 404)) setDenied(true);
      else setError(errorMessage(e));
    }
  }, [base, publicId]);

  useEffect(() => { void load(); }, [load]);

  // Persönlichen Link im selben Tab öffnen (nur das Fragment ändert sich) → erneut laden
  useEffect(() => {
    const onHash = () => { if (window.location.hash.length > 1) void load(); };
    window.addEventListener('hashchange', onHash);
    return () => window.removeEventListener('hashchange', onHash);
  }, [load]);

  const sendEmail = async (e: FormEvent) => {
    e.preventDefault();
    setError('');
    try {
      await api(`${base}/email`, { method: 'POST', body: { email } });
      setEmailSent(true);
    } catch (err) {
      setError(errorMessage(err));
    }
  };

  const forget = async () => {
    await api(`${base}/session`, { method: 'DELETE' }).catch(() => undefined);
    forgetConversation(publicId);
    navigate('/finder');
  };

  if (denied) {
    return (
      <FinderLayout>
        <div className="card">
          <h1>{t('resume.denied')}</h1>
          <p>{t('resume.deniedText')}</p>
          <Link className="btn" to="/finder/recover">{t('resume.recover')}</Link>
        </div>
      </FinderLayout>
    );
  }
  if (!conv) {
    return <FinderLayout>{error ? <Alert kind="error">{error}</Alert> : <Loading />}</FinderLayout>;
  }

  return (
    <FinderLayout type={conv.itemType}>
      {state.justCreated && state.resumeLink && (
        <div className="card">
          <Alert kind="ok">{t('resume.success')}</Alert>
          <p className="small">{t('resume.text')}</p>
          <CopyBox value={state.resumeLink} label={t('resume.link')} />
          {!state.emailGiven && !conv.finderEmail && !emailSent && (
            <form onSubmit={sendEmail}>
              <Field label={t('resume.emailTitle')}>
                {(id) => (
                  <div className="row">
                    <input id={id} type="email" value={email} onChange={(e) => setEmail(e.target.value)} style={{ flex: 1 }} required />
                    <button className="btn secondary" type="submit">{t('common.send')}</button>
                  </div>
                )}
              </Field>
            </form>
          )}
          {(emailSent || state.emailGiven) && <Alert kind="info">{t('resume.emailSent')}</Alert>}
        </div>
      )}
      <div className="card">
        <h1 style={{ marginBottom: 4 }}>{conv.itemType === 'CONTACTME' ? 'ContactMe' : 'FindMe'}{conv.itemName ? ` – ${conv.itemName}` : ''}</h1>
        <p className="muted small">{t('chat.title')}</p>
        <Alert kind="error">{error}</Alert>
        <ChatView base={base} viewer="FINDER" initial={conv} reload={load}
          extraActions={<ConfirmButton question={t('resume.forgetConfirm')} onConfirm={forget}>{t('resume.forget')}</ConfirmButton>} />
      </div>
    </FinderLayout>
  );
}
