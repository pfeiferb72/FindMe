import { useState, type FormEvent } from 'react';
import { api, errorMessage } from '../api/client';
import { useI18n } from '../lib/i18n';
import { Alert, Checkbox, Field, Modal } from './ui';

export const REPORT_REASONS = ['SPAM', 'HARASSMENT', 'FRAUD', 'ILLEGAL', 'PRIVACY', 'OTHER'] as const;

/** Freigabemaske für Kontaktdaten (Modul F): Auswahl je Feld und ausdrückliche Bestätigung. */
export function ShareDialog({ endpoint, defaults, onClose, onDone }: {
  endpoint: string;
  defaults?: { name?: string; email?: string; phone?: string };
  onClose: () => void;
  onDone: () => void;
}) {
  const { t } = useI18n();
  const [useName, setUseName] = useState(false);
  const [useEmail, setUseEmail] = useState(false);
  const [usePhone, setUsePhone] = useState(false);
  const [name, setName] = useState(defaults?.name ?? '');
  const [email, setEmail] = useState(defaults?.email ?? '');
  const [phone, setPhone] = useState(defaults?.phone ?? '');
  const [confirmed, setConfirmed] = useState(false);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const nothing = !(useName && name.trim()) && !(useEmail && email.trim()) && !(usePhone && phone.trim());

  const submit = async (e: FormEvent) => {
    e.preventDefault();
    setBusy(true);
    setError('');
    try {
      await api(endpoint, {
        method: 'POST',
        body: {
          name: useName ? name : null,
          email: useEmail ? email : null,
          phone: usePhone ? phone : null,
          confirmed,
        },
      });
      onDone();
    } catch (err) {
      setError(errorMessage(err));
    } finally {
      setBusy(false);
    }
  };

  return (
    <Modal title={t('share.title')} onClose={onClose}>
      <form onSubmit={submit}>
        <p className="muted small">{t('share.intro')}</p>
        <Alert kind="error">{error}</Alert>
        <Checkbox checked={useName} onChange={setUseName}>{t('common.name')}</Checkbox>
        {useName && <Field label={t('common.name')}>{(id) => <input id={id} type="text" value={name} onChange={(e) => setName(e.target.value)} maxLength={200} />}</Field>}
        <Checkbox checked={useEmail} onChange={setUseEmail}>{t('common.email')}</Checkbox>
        {useEmail && <Field label={t('common.email')}>{(id) => <input id={id} type="email" value={email} onChange={(e) => setEmail(e.target.value)} maxLength={320} />}</Field>}
        <Checkbox checked={usePhone} onChange={setUsePhone}>{t('common.phone')}</Checkbox>
        {usePhone && <Field label={t('common.phone')}>{(id) => <input id={id} type="tel" value={phone} onChange={(e) => setPhone(e.target.value)} maxLength={40} />}</Field>}
        {nothing ? (
          <p className="muted small">{t('share.none')}</p>
        ) : (
          <Checkbox checked={confirmed} onChange={setConfirmed}>{t('share.confirm')}</Checkbox>
        )}
        <div className="row">
          <button className="btn" type="submit" disabled={busy || nothing || !confirmed}>{t('share.submit')}</button>
          <button className="btn ghost" type="button" onClick={onClose}>{t('common.cancel')}</button>
        </div>
      </form>
    </Modal>
  );
}

/** Missbrauch melden. {@code extra} wird z. B. um PoW-Lösung oder messageId ergänzt. */
export function ReportDialog({ endpoint, extra, onClose, prepare }: {
  endpoint: string;
  extra?: Record<string, unknown>;
  onClose: () => void;
  prepare?: () => Promise<Record<string, unknown>>;
}) {
  const { t } = useI18n();
  const [reason, setReason] = useState<string>('SPAM');
  const [details, setDetails] = useState('');
  const [error, setError] = useState('');
  const [done, setDone] = useState(false);
  const [busy, setBusy] = useState(false);

  const submit = async (e: FormEvent) => {
    e.preventDefault();
    setBusy(true);
    setError('');
    try {
      const more = prepare ? await prepare() : {};
      await api(endpoint, { method: 'POST', body: { reason, details, ...(extra ?? {}), ...more } });
      setDone(true);
    } catch (err) {
      setError(errorMessage(err));
    } finally {
      setBusy(false);
    }
  };

  return (
    <Modal title={t('report.title')} onClose={onClose}>
      {done ? (
        <>
          <Alert kind="ok">{t('report.done')}</Alert>
          <button className="btn" type="button" onClick={onClose}>{t('common.close')}</button>
        </>
      ) : (
        <form onSubmit={submit}>
          <Alert kind="error">{error}</Alert>
          <Field label={t('report.reason')}>
            {(id) => (
              <select id={id} value={reason} onChange={(e) => setReason(e.target.value)}>
                {REPORT_REASONS.map((r) => <option key={r} value={r}>{t('report.' + r)}</option>)}
              </select>
            )}
          </Field>
          <Field label={`${t('common.details')} (${t('common.optional')})`}>
            {(id) => <textarea id={id} value={details} onChange={(e) => setDetails(e.target.value)} maxLength={2000} />}
          </Field>
          <div className="row">
            <button className="btn danger" type="submit" disabled={busy}>{busy ? t('common.securityCheck') : t('report.submit')}</button>
            <button className="btn ghost" type="button" onClick={onClose}>{t('common.cancel')}</button>
          </div>
        </form>
      )}
    </Modal>
  );
}
