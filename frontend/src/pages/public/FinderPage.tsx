import { useEffect, useRef, useState, type FormEvent } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { api, ApiError, errorMessage } from '../../api/client';
import type { ContactResponse, PublicPage } from '../../api/types';
import { ReportDialog } from '../../components/dialogs';
import { PublicPageView } from '../../components/PublicPageView';
import { Alert, Field, Loading } from '../../components/ui';
import { loadConversations, rememberConversation } from '../../lib/finderStore';
import { useI18n } from '../../lib/i18n';
import { fetchAndSolve, type PowSolution } from '../../lib/pow';
import { FinderLayout } from './FinderLayout';

/** Öffentliche Finder-Seite nach dem Scannen (Modul D). */
export default function FinderPage() {
  const { token = '' } = useParams();
  const { t, lang } = useI18n();
  const navigate = useNavigate();
  const [page, setPage] = useState<PublicPage>();
  const [notFound, setNotFound] = useState(false);
  const [loadError, setLoadError] = useState('');
  const [message, setMessage] = useState('');
  const [place, setPlace] = useState('');
  const [email, setEmail] = useState('');
  const [website, setWebsite] = useState('');
  const [coords, setCoords] = useState<{ lat: number; lng: number; acc: number } | null>(null);
  const [photo, setPhoto] = useState<File | null>(null);
  const [photoPreview, setPhotoPreview] = useState<string>('');
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const [showReport, setShowReport] = useState(false);
  const pow = useRef<Promise<PowSolution> | null>(null);
  const existing = loadConversations().find((c) => c.qrToken === token);

  useEffect(() => {
    let active = true;
    api<PublicPage>(`/api/public/f/${encodeURIComponent(token)}?lang=${lang}`)
      .then((p) => {
        if (!active) return;
        setPage(p);
        if (p.state === 'ACTIVE' && p.powDifficulty > 0) {
          // Bot-Schutz bereits im Hintergrund lösen, damit das Absenden sofort möglich ist.
          pow.current = fetchAndSolve();
          pow.current.catch(() => { pow.current = null; });
        }
      })
      .catch((e) => {
        if (!active) return;
        if (e instanceof ApiError && e.status === 404) setNotFound(true);
        else setLoadError(errorMessage(e));
      });
    return () => { active = false; };
  }, [token, lang]);

  useEffect(() => {
    if (!photo) {
      setPhotoPreview('');
      return;
    }
    const url = URL.createObjectURL(photo);
    setPhotoPreview(url);
    return () => URL.revokeObjectURL(url);
  }, [photo]);

  const solved = async (): Promise<PowSolution> => {
    if (!page || page.powDifficulty <= 0) {
      return { powChallenge: '', powNonce: '' };
    }
    if (!pow.current) {
      pow.current = fetchAndSolve();
    }
    const s = await pow.current;
    pow.current = null;
    return s;
  };

  const locate = () => {
    if (!window.isSecureContext) {
      setError(t('finder.locationNeedsHttps'));
      return;
    }
    if (!navigator.geolocation) {
      setError(t('finder.locationDenied'));
      return;
    }
    navigator.geolocation.getCurrentPosition(
      (p) => setCoords({ lat: p.coords.latitude, lng: p.coords.longitude, acc: Math.round(p.coords.accuracy) }),
      () => setError(t('finder.locationDenied')),
      { enableHighAccuracy: true, timeout: 15_000 },
    );
  };

  const submit = async (e: FormEvent) => {
    e.preventDefault();
    setBusy(true);
    setError('');
    try {
      const solution = await solved();
      const res = await api<ContactResponse>(`/api/public/f/${encodeURIComponent(token)}/contact`, {
        method: 'POST',
        body: {
          message,
          foundLocation: place || null,
          latitude: coords?.lat ?? null,
          longitude: coords?.lng ?? null,
          accuracy: coords?.acc ?? null,
          email: email || null,
          language: lang,
          website,
          ...solution,
        },
      });
      if (photo) {
        const form = new FormData();
        form.append('file', photo);
        await api(`/api/public/conversations/${res.conversationId}/attachments`, {
          method: 'POST', body: form, headers: { 'X-Finder-Token': res.accessToken },
        }).catch(() => undefined);
      }
      rememberConversation({ publicId: res.conversationId, qrToken: token, itemName: page?.itemName, itemType: page?.itemType, createdAt: new Date().toISOString() });
      navigate(`/c/${res.conversationId}`, { state: { justCreated: true, resumeLink: res.resumeLink, emailGiven: !!email } });
    } catch (err) {
      setError(errorMessage(err));
      pow.current = null;
    } finally {
      setBusy(false);
    }
  };

  if (notFound) {
    return <FinderLayout><div className="card"><h1>{t('finder.notFound')}</h1><Link to="/">{t('app.name')}</Link></div></FinderLayout>;
  }
  if (loadError) {
    return <FinderLayout><Alert kind="error">{loadError}</Alert></FinderLayout>;
  }
  if (!page) {
    return <FinderLayout><Loading /></FinderLayout>;
  }
  if (page.state === 'UNASSIGNED') {
    return (
      <FinderLayout type={page.itemType}>
        <div className="card">
          <h1>{t('finder.unassigned')}</h1>
          <p>{t('finder.unassignedText')}</p>
          <Link className="btn" to={`/app/activate?token=${encodeURIComponent(token)}`}>{t('finder.activate')}</Link>
        </div>
      </FinderLayout>
    );
  }
  if (page.state === 'INACTIVE') {
    return <FinderLayout><div className="card"><h1>{t('finder.inactive')}</h1></div></FinderLayout>;
  }

  const type = page.itemType ?? 'FINDME';
  const contact = type === 'CONTACTME';
  return (
    <FinderLayout type={type}>
      <div className="card">
        <PublicPageView page={page} photoUrl={`/api/public/f/${encodeURIComponent(token)}/photo`} />
        {existing && (
          <Alert kind="info">
            {t('finder.existing')} <Link to={`/c/${existing.publicId}`}>{t('finder.openExisting')}</Link>
          </Alert>
        )}
        <form onSubmit={submit} noValidate>
          <Alert kind="error">{error}</Alert>
          <Field label={t('finder.message')}>
            {(id) => <textarea id={id} required maxLength={2000} value={message} onChange={(e) => setMessage(e.target.value)}
              placeholder={t('finder.messagePlaceholder.' + type)} />}
          </Field>
          <Field label={contact ? t('finder.place.CONTACTME') : `${t('finder.location')} (${t('common.optional')})`}>
            {(id) => <input id={id} type="text" maxLength={500} value={place} onChange={(e) => setPlace(e.target.value)} placeholder={t('finder.locationPlaceholder')} />}
          </Field>
          <div className="actions-line">
            {coords ? (
              <span className="small">📍 {t('finder.locationAdded', { acc: coords.acc })} – <button type="button" className="linkbtn" onClick={() => setCoords(null)}>{t('finder.locationRemove')}</button></span>
            ) : (
              <button type="button" className="btn ghost small" onClick={locate}>📍 {t('finder.shareLocation')}</button>
            )}
            <input type="file" id="finder-photo" accept="image/jpeg,image/png" className="visually-hidden"
              onChange={(e) => setPhoto(e.target.files?.[0] ?? null)} />
            <label htmlFor="finder-photo" className="btn ghost small" style={{ marginBottom: 0 }}>📷 {t('finder.photo')}</label>
          </div>
          {photoPreview && (
            <div className="field">
              <img src={photoPreview} alt="" style={{ maxHeight: 160, borderRadius: 8 }} />
              <div className="hint">{t('finder.photoHint')} <button type="button" className="linkbtn" onClick={() => setPhoto(null)}>{t('common.delete')}</button></div>
            </div>
          )}
          <Field label={`${t('finder.email')} (${t('common.optional')})`} hint={t('finder.emailHint')}>
            {(id) => <input id={id} type="email" maxLength={320} value={email} onChange={(e) => setEmail(e.target.value)} autoComplete="email" />}
          </Field>
          <div className="honeypot" aria-hidden="true">
            <label htmlFor="website">Website</label>
            <input id="website" name="website" tabIndex={-1} autoComplete="off" value={website} onChange={(e) => setWebsite(e.target.value)} />
          </div>
          <p className="hint">{t('finder.privacy')}</p>
          <button className={`btn block ${contact ? 'contact' : ''}`} type="submit" disabled={busy || !message.trim()}>
            {busy ? t('common.securityCheck') : t('finder.send')}
          </button>
          <p className="center small muted" style={{ marginTop: 10 }}>✔ {t('finder.noRegistration')}</p>
        </form>
      </div>
      <p className="center"><button type="button" className="linkbtn small" onClick={() => setShowReport(true)}>{t('finder.report')}</button></p>
      {showReport && (
        <ReportDialog endpoint="/api/public/reports" extra={{ qrToken: token }} prepare={async () => ({ ...(await fetchAndSolve()) })}
          onClose={() => setShowReport(false)} />
      )}
    </FinderLayout>
  );
}
