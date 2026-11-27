import { useState, type FormEvent, type ReactNode } from 'react';
import { api, errorMessage } from '../../api/client';
import type { LoginResponse, SessionInfo } from '../../api/types';
import { Alert, Field } from '../../components/ui';
import { useI18n } from '../../lib/i18n';

/** Zweistufige Anmeldung (Passwort, ggf. TOTP) – genutzt von Portal und Administration. */
export function LoginForm({ onSuccess, footer }: { onSuccess: (s: SessionInfo) => void; footer?: ReactNode }) {
  const { t } = useI18n();
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [code, setCode] = useState('');
  const [mfa, setMfa] = useState(false);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const [unverified, setUnverified] = useState(false);
  const [resent, setResent] = useState(false);

  const submit = async (e: FormEvent) => {
    e.preventDefault();
    setBusy(true);
    setError('');
    try {
      if (!mfa) {
        const res = await api<LoginResponse>('/api/auth/login', { method: 'POST', body: { email, password } });
        if (res.mfaRequired) {
          setMfa(true);
        } else if (res.session) {
          onSuccess(res.session);
        }
      } else {
        const res = await api<LoginResponse>('/api/auth/login/2fa', { method: 'POST', body: { code } });
        if (res.session) {
          onSuccess(res.session);
        }
      }
    } catch (err) {
      setError(errorMessage(err));
      setUnverified(err instanceof Error && 'code' in err && (err as { code: string }).code === 'EMAIL_NOT_VERIFIED');
      if (err instanceof Error && 'code' in err && (err as { code: string }).code === 'MFA_SESSION_EXPIRED') {
        setMfa(false);
        setCode('');
      }
    } finally {
      setBusy(false);
    }
  };

  const resend = async () => {
    await api('/api/auth/resend-verification', { method: 'POST', body: { email } }).catch(() => undefined);
    setResent(true);
  };

  return (
    <form onSubmit={submit}>
      <Alert kind="error">{error}</Alert>
      {unverified && !resent && <p><button type="button" className="linkbtn" onClick={resend}>{t('auth.resend')}</button></p>}
      {resent && <Alert kind="info">{t('auth.resent')}</Alert>}
      {!mfa ? (
        <>
          <Field label={t('common.email')}>{(id) => <input id={id} type="email" autoComplete="username" required value={email} onChange={(e) => setEmail(e.target.value)} />}</Field>
          <Field label={t('common.password')}>{(id) => <input id={id} type="password" autoComplete="current-password" required value={password} onChange={(e) => setPassword(e.target.value)} />}</Field>
        </>
      ) : (
        <>
          <h2>{t('auth.mfaTitle')}</h2>
          <p className="muted">{t('auth.mfaText')}</p>
          <Field label={t('auth.mfaCode')}>{(id) => <input id={id} type="text" inputMode="numeric" autoComplete="one-time-code" autoFocus required value={code} onChange={(e) => setCode(e.target.value)} maxLength={20} />}</Field>
        </>
      )}
      <button className="btn block" type="submit" disabled={busy}>{mfa ? t('auth.verify') : t('auth.login')}</button>
      {footer}
    </form>
  );
}
