import { useEffect, useState, type FormEvent } from 'react';
import { useNavigate } from 'react-router-dom';
import { api, download, errorMessage } from '../../api/client';
import type { Profile } from '../../api/types';
import { Alert, Checkbox, Field, Loading } from '../../components/ui';
import { useAuth } from '../../lib/auth';
import { useI18n, type Lang } from '../../lib/i18n';

function ProfileSection({ profile, onSaved }: { profile: Profile; onSaved: (p: Profile) => void }) {
  const { t, setLang } = useI18n();
  const [p, setP] = useState(profile);
  const [msg, setMsg] = useState('');
  const [error, setError] = useState('');
  const submit = async (e: FormEvent) => {
    e.preventDefault();
    setMsg('');
    setError('');
    try {
      const saved = await api<Profile>('/api/users/me', {
        method: 'PATCH',
        body: {
          firstName: p.firstName ?? '', lastName: p.lastName ?? '', phone: p.phone ?? '', contactEmail: p.contactEmail ?? '',
          preferredLanguage: p.preferredLanguage,
          notifyEmailNewConversation: p.notifyEmailNewConversation, notifyEmailNewMessage: p.notifyEmailNewMessage,
          notifyEmailItemReturned: p.notifyEmailItemReturned, notifyEmailContactShared: p.notifyEmailContactShared,
          notifyEmailSystem: p.notifyEmailSystem,
        },
      });
      setP(saved);
      onSaved(saved);
      setLang(saved.preferredLanguage as Lang);
      setMsg(t('common.saved'));
    } catch (err) {
      setError(errorMessage(err));
    }
  };
  const flag = (k: keyof Profile, label: string) => (
    <Checkbox checked={Boolean(p[k])} onChange={(v) => setP({ ...p, [k]: v })}>{label}</Checkbox>
  );
  return (
    <form className="card" onSubmit={submit}>
      <h2>{t('settings.profile')}</h2>
      <p className="muted small">{t('settings.profileHint')}</p>
      <Alert kind="ok">{msg}</Alert>
      <Alert kind="error">{error}</Alert>
      <div className="grid two">
        <Field label={t('settings.firstName')}>{(id) => <input id={id} type="text" value={p.firstName ?? ''} onChange={(e) => setP({ ...p, firstName: e.target.value })} maxLength={100} autoComplete="given-name" />}</Field>
        <Field label={t('settings.lastName')}>{(id) => <input id={id} type="text" value={p.lastName ?? ''} onChange={(e) => setP({ ...p, lastName: e.target.value })} maxLength={100} autoComplete="family-name" />}</Field>
        <Field label={t('common.phone')}>{(id) => <input id={id} type="tel" value={p.phone ?? ''} onChange={(e) => setP({ ...p, phone: e.target.value })} maxLength={40} autoComplete="tel" />}</Field>
        <Field label={t('settings.contactEmail')}>{(id) => <input id={id} type="email" value={p.contactEmail ?? ''} onChange={(e) => setP({ ...p, contactEmail: e.target.value })} maxLength={320} />}</Field>
        <Field label={t('common.language')}>
          {(id) => <select id={id} value={p.preferredLanguage} onChange={(e) => setP({ ...p, preferredLanguage: e.target.value })}><option value="de">Deutsch</option><option value="en">English</option></select>}
        </Field>
      </div>
      <h3>{t('settings.notifications')}</h3>
      {flag('notifyEmailNewConversation', t('settings.n.newConversation'))}
      {flag('notifyEmailNewMessage', t('settings.n.newMessage'))}
      {flag('notifyEmailItemReturned', t('settings.n.itemReturned'))}
      {flag('notifyEmailContactShared', t('settings.n.contactShared'))}
      {flag('notifyEmailSystem', t('settings.n.system'))}
      <p className="hint">{t('settings.n.security')}</p>
      <button className="btn" type="submit">{t('common.save')}</button>
    </form>
  );
}

function TwoFactorSection({ profile, reload }: { profile: Profile; reload: () => void }) {
  const { t } = useI18n();
  const [setup, setSetup] = useState<{ secret: string; otpauthUri: string; qrDataUrl: string } | null>(null);
  const [code, setCode] = useState('');
  const [password, setPassword] = useState('');
  const [codes, setCodes] = useState<string[] | null>(null);
  const [relogin, setRelogin] = useState(false);
  const [error, setError] = useState('');
  const start = async () => {
    setError('');
    try {
      setSetup(await api('/api/users/me/2fa/setup', { method: 'POST' }));
    } catch (e) {
      setError(errorMessage(e));
    }
  };
  const enable = async (e: FormEvent) => {
    e.preventDefault();
    setError('');
    try {
      const res = await api<{ recoveryCodes: string[]; reloginRequired: boolean }>('/api/users/me/2fa/enable', { method: 'POST', body: { code } });
      setCodes(res.recoveryCodes);
      setRelogin(res.reloginRequired);
      setSetup(null);
      setCode('');
      reload();
    } catch (err) {
      setError(errorMessage(err));
    }
  };
  const disable = async (e: FormEvent) => {
    e.preventDefault();
    setError('');
    try {
      await api('/api/users/me/2fa/disable', { method: 'POST', body: { password, code } });
      setPassword('');
      setCode('');
      reload();
    } catch (err) {
      setError(errorMessage(err));
    }
  };
  return (
    <div className="card">
      <h2>{t('settings.twoFactor')}</h2>
      <Alert kind="error">{error}</Alert>
      {codes && (
        <Alert kind="warn">
          <p>{t('settings.2faCodes')}</p>
          <pre className="mono">{codes.join('\n')}</pre>
          {relogin && <p>{t('settings.2faRelogin')}</p>}
        </Alert>
      )}
      {profile.totpEnabled ? (
        <form onSubmit={disable}>
          <p>{t('settings.2faOn', { n: profile.recoveryCodesLeft })}</p>
          <div className="grid two">
            <Field label={t('common.password')}>{(id) => <input id={id} type="password" required value={password} onChange={(e) => setPassword(e.target.value)} autoComplete="current-password" />}</Field>
            <Field label={t('auth.mfaCode')}>{(id) => <input id={id} type="text" inputMode="numeric" required value={code} onChange={(e) => setCode(e.target.value)} autoComplete="one-time-code" />}</Field>
          </div>
          <button className="btn danger" type="submit">{t('settings.2faDisable')}</button>
        </form>
      ) : setup ? (
        <form onSubmit={enable}>
          <p className="small">{t('settings.2faScan')}</p>
          <img src={setup.qrDataUrl} alt={setup.otpauthUri} width={200} height={200} />
          <p className="mono small">{setup.secret}</p>
          <Field label={t('auth.mfaCode')}>{(id) => <input id={id} type="text" inputMode="numeric" required value={code} onChange={(e) => setCode(e.target.value)} autoComplete="one-time-code" maxLength={6} />}</Field>
          <button className="btn" type="submit">{t('settings.2faEnable')}</button>
        </form>
      ) : (
        <>
          <p>{t('settings.2faOff')}</p>
          <button className="btn" type="button" onClick={start}>{t('settings.2faSetup')}</button>
        </>
      )}
    </div>
  );
}

function SecuritySection({ profile }: { profile: Profile }) {
  const { t } = useI18n();
  const { logout } = useAuth();
  const navigate = useNavigate();
  const [current, setCurrent] = useState('');
  const [next, setNext] = useState('');
  const [newEmail, setNewEmail] = useState('');
  const [emailPassword, setEmailPassword] = useState('');
  const [msg, setMsg] = useState('');
  const [error, setError] = useState('');
  const changePassword = async (e: FormEvent) => {
    e.preventDefault();
    setMsg('');
    setError('');
    try {
      await api('/api/users/me/password', { method: 'POST', body: { currentPassword: current, newPassword: next } });
      setCurrent('');
      setNext('');
      setMsg(t('settings.passwordChanged'));
    } catch (err) {
      setError(errorMessage(err));
    }
  };
  const changeEmail = async (e: FormEvent) => {
    e.preventDefault();
    setError('');
    try {
      await api('/api/users/me/email', { method: 'POST', body: { newEmail, password: emailPassword } });
      window.alert(t('settings.emailChanged'));
      await logout();
      navigate('/login');
    } catch (err) {
      setError(errorMessage(err));
    }
  };
  return (
    <div className="card">
      <h2>{t('settings.security')}</h2>
      <Alert kind="ok">{msg}</Alert>
      <Alert kind="error">{error}</Alert>
      <form onSubmit={changePassword}>
        <h3>{t('settings.changePassword')}</h3>
        <div className="grid two">
          <Field label={t('settings.currentPassword')}>{(id) => <input id={id} type="password" required value={current} onChange={(e) => setCurrent(e.target.value)} autoComplete="current-password" />}</Field>
          <Field label={t('settings.newPassword')} hint={t('auth.passwordHint')}>{(id) => <input id={id} type="password" required value={next} onChange={(e) => setNext(e.target.value)} autoComplete="new-password" />}</Field>
        </div>
        <button className="btn secondary" type="submit">{t('common.save')}</button>
      </form>
      <form onSubmit={changeEmail} style={{ marginTop: 20 }}>
        <h3>{t('settings.changeEmail')}</h3>
        <p className="small muted">{profile.email}</p>
        <div className="grid two">
          <Field label={t('settings.newEmail')}>{(id) => <input id={id} type="email" required value={newEmail} onChange={(e) => setNewEmail(e.target.value)} />}</Field>
          <Field label={t('common.password')}>{(id) => <input id={id} type="password" required value={emailPassword} onChange={(e) => setEmailPassword(e.target.value)} autoComplete="current-password" />}</Field>
        </div>
        <button className="btn secondary" type="submit">{t('common.save')}</button>
      </form>
    </div>
  );
}

function DataSection({ profile }: { profile: Profile }) {
  const { t } = useI18n();
  const { logout } = useAuth();
  const navigate = useNavigate();
  const [password, setPassword] = useState('');
  const [error, setError] = useState('');
  const remove = async (e: FormEvent) => {
    e.preventDefault();
    if (!window.confirm(t('settings.deleteConfirm') + '?')) {
      return;
    }
    try {
      await api('/api/users/me', { method: 'DELETE', body: { password } });
      await logout();
      navigate('/');
    } catch (err) {
      setError(errorMessage(err));
    }
  };
  return (
    <div className="card">
      <h2>{t('settings.plan')}</h2>
      <p>{t('settings.planInfo', { plan: profile.plan, items: profile.maxItems, qr: profile.maxQrPerItem })}</p>
      <h2>{t('settings.data')}</h2>
      <button className="btn secondary" type="button" onClick={() => download('/api/users/me/export', 'findme-datenexport.json')}>{t('settings.export')}</button>
      <form onSubmit={remove} style={{ marginTop: 20 }}>
        <h3>{t('settings.delete')}</h3>
        <p className="small muted">{t('settings.deleteText')}</p>
        <Alert kind="error">{error}</Alert>
        <Field label={t('common.password')}>{(id) => <input id={id} type="password" required value={password} onChange={(e) => setPassword(e.target.value)} autoComplete="current-password" />}</Field>
        <button className="btn danger" type="submit">{t('settings.deleteConfirm')}</button>
      </form>
    </div>
  );
}

export default function Settings() {
  const { t } = useI18n();
  const [profile, setProfile] = useState<Profile>();
  const [error, setError] = useState('');
  const load = () => api<Profile>('/api/users/me').then(setProfile).catch((e) => setError(errorMessage(e)));
  useEffect(() => { void load(); }, []);
  if (error) return <Alert kind="error">{error}</Alert>;
  if (!profile) return <Loading />;
  return (
    <>
      <h1>{t('settings.title')}</h1>
      <ProfileSection profile={profile} onSaved={setProfile} />
      <TwoFactorSection profile={profile} reload={load} />
      <SecuritySection profile={profile} />
      <DataSection profile={profile} />
    </>
  );
}
