import { useEffect, useState, type FormEvent } from 'react';
import { Link, useLocation, useNavigate, useSearchParams } from 'react-router-dom';
import { api, errorMessage } from '../../api/client';
import { Alert, Checkbox, Field, Loading } from '../../components/ui';
import { useAuth } from '../../lib/auth';
import { useI18n } from '../../lib/i18n';
import { FinderLayout } from '../public/FinderLayout';
import { LoginForm } from './LoginForm';

export function LoginPage() {
  const { t } = useI18n();
  const { setSession } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const from = (location.state as { from?: string } | null)?.from ?? '/app';
  return (
    <FinderLayout>
      <div className="card">
        <h1>{t('auth.loginTitle')}</h1>
        <LoginForm onSuccess={(s) => { setSession(s); navigate(from, { replace: true }); }}
          footer={
            <div className="stack" style={{ marginTop: 16 }}>
              <Link to="/forgot-password">{t('auth.forgot')}</Link>
              <div>{t('auth.noAccount')} <Link to="/register">{t('auth.register')}</Link></div>
            </div>
          } />
      </div>
    </FinderLayout>
  );
}

export function RegisterPage() {
  const { t, lang } = useI18n();
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [repeat, setRepeat] = useState('');
  const [accept, setAccept] = useState(false);
  const [error, setError] = useState('');
  const [fields, setFields] = useState<Record<string, string>>({});
  const [done, setDone] = useState(false);
  const [busy, setBusy] = useState(false);

  const submit = async (e: FormEvent) => {
    e.preventDefault();
    if (password !== repeat) {
      setError(t('auth.passwordMismatch'));
      return;
    }
    setBusy(true);
    setError('');
    try {
      await api('/api/auth/register', { method: 'POST', body: { email, password, language: lang, acceptPrivacy: accept } });
      setDone(true);
    } catch (err) {
      setError(errorMessage(err));
      setFields((err as { fields?: Record<string, string> }).fields ?? {});
    } finally {
      setBusy(false);
    }
  };

  return (
    <FinderLayout>
      <div className="card">
        <h1>{t('auth.registerTitle')}</h1>
        {done ? <Alert kind="ok">{t('auth.registered')}</Alert> : (
          <form onSubmit={submit}>
            <Alert kind="error">{error}</Alert>
            <Field label={t('common.email')} error={fields.email}>{(id) => <input id={id} type="email" autoComplete="email" required value={email} onChange={(e) => setEmail(e.target.value)} />}</Field>
            <Field label={t('common.password')} hint={t('auth.passwordHint')} error={fields.password}>{(id) => <input id={id} type="password" autoComplete="new-password" required minLength={10} value={password} onChange={(e) => setPassword(e.target.value)} />}</Field>
            <Field label={t('auth.passwordRepeat')}>{(id) => <input id={id} type="password" autoComplete="new-password" required value={repeat} onChange={(e) => setRepeat(e.target.value)} />}</Field>
            <Checkbox checked={accept} onChange={setAccept}>
              <Link to="/privacy" target="_blank">{t('common.privacy')}</Link>: {t('auth.acceptPrivacy')}
            </Checkbox>
            <button className="btn block" type="submit" disabled={busy || !accept}>{t('auth.register')}</button>
          </form>
        )}
        <p style={{ marginTop: 16 }}>{t('auth.haveAccount')} <Link to="/login">{t('auth.login')}</Link></p>
      </div>
    </FinderLayout>
  );
}

export function VerifyEmailPage() {
  const { t } = useI18n();
  const [params] = useSearchParams();
  const [state, setState] = useState<'busy' | 'ok' | 'error'>('busy');
  const [error, setError] = useState('');
  useEffect(() => {
    api('/api/auth/verify-email', { method: 'POST', body: { token: params.get('token') ?? '' } })
      .then(() => setState('ok'))
      .catch((e) => { setState('error'); setError(errorMessage(e)); });
  }, [params]);
  return (
    <FinderLayout>
      <div className="card">
        {state === 'busy' && <><p>{t('auth.verifying')}</p><Loading /></>}
        {state === 'ok' && <><Alert kind="ok">{t('auth.verified')}</Alert><Link className="btn" to="/login">{t('auth.login')}</Link></>}
        {state === 'error' && <Alert kind="error">{error}</Alert>}
      </div>
    </FinderLayout>
  );
}

export function ForgotPasswordPage() {
  const { t } = useI18n();
  const [email, setEmail] = useState('');
  const [done, setDone] = useState(false);
  const [error, setError] = useState('');
  const submit = async (e: FormEvent) => {
    e.preventDefault();
    try {
      await api('/api/auth/password/forgot', { method: 'POST', body: { email } });
      setDone(true);
    } catch (err) {
      setError(errorMessage(err));
    }
  };
  return (
    <FinderLayout>
      <div className="card">
        <h1>{t('auth.forgotTitle')}</h1>
        {done ? <Alert kind="ok">{t('auth.forgotSent')}</Alert> : (
          <form onSubmit={submit}>
            <Alert kind="error">{error}</Alert>
            <Field label={t('common.email')}>{(id) => <input id={id} type="email" required value={email} onChange={(e) => setEmail(e.target.value)} />}</Field>
            <button className="btn" type="submit">{t('common.send')}</button>
          </form>
        )}
      </div>
    </FinderLayout>
  );
}

export function ResetPasswordPage() {
  const { t } = useI18n();
  const [params] = useSearchParams();
  const [password, setPassword] = useState('');
  const [repeat, setRepeat] = useState('');
  const [done, setDone] = useState(false);
  const [error, setError] = useState('');
  const submit = async (e: FormEvent) => {
    e.preventDefault();
    if (password !== repeat) {
      setError(t('auth.passwordMismatch'));
      return;
    }
    try {
      await api('/api/auth/password/reset', { method: 'POST', body: { token: params.get('token') ?? '', password } });
      setDone(true);
    } catch (err) {
      setError(errorMessage(err));
    }
  };
  return (
    <FinderLayout>
      <div className="card">
        <h1>{t('auth.resetTitle')}</h1>
        {done ? <><Alert kind="ok">{t('auth.resetDone')}</Alert><Link className="btn" to="/login">{t('auth.login')}</Link></> : (
          <form onSubmit={submit}>
            <Alert kind="error">{error}</Alert>
            <Field label={t('settings.newPassword')} hint={t('auth.passwordHint')}>{(id) => <input id={id} type="password" autoComplete="new-password" required value={password} onChange={(e) => setPassword(e.target.value)} />}</Field>
            <Field label={t('auth.passwordRepeat')}>{(id) => <input id={id} type="password" autoComplete="new-password" required value={repeat} onChange={(e) => setRepeat(e.target.value)} />}</Field>
            <button className="btn" type="submit">{t('common.save')}</button>
          </form>
        )}
      </div>
    </FinderLayout>
  );
}
