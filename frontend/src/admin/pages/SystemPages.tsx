import { useMemo, useState, type FormEvent } from 'react';
import { api, errorMessage } from '../../api/client';
import type { Row } from '../../api/types';
import { Alert, Checkbox, Field, Loading, useAsync } from '../../components/ui';
import { DataTable } from '../common';

interface Setting { key: string; value: string; valueType: string; description?: string }

/** Systemkonfiguration ohne Codeänderung (Kap. 7.5). */
export function SettingsPage() {
  const settings = useAsync(() => api<Setting[]>('/api/admin/settings'), []);
  const [changes, setChanges] = useState<Record<string, string>>({});
  const [newKey, setNewKey] = useState('');
  const [newValue, setNewValue] = useState('');
  const [error, setError] = useState('');
  const [msg, setMsg] = useState('');
  const groups = useMemo(() => {
    const g: Record<string, Setting[]> = {};
    for (const s of settings.data ?? []) {
      (g[s.key.split('.')[0]] ??= []).push(s);
    }
    return g;
  }, [settings.data]);
  const save = async (values: Record<string, string>) => {
    setError('');
    setMsg('');
    try {
      await api('/api/admin/settings', { method: 'PATCH', body: { values } });
      setChanges({});
      setMsg('Gespeichert');
      settings.reload();
    } catch (e) {
      setError(errorMessage(e));
    }
  };
  const runRetention = async () => {
    setError('');
    try {
      const r = await api<Record<string, number>>('/api/admin/retention/run', { method: 'POST' });
      setMsg('Aufbewahrungslauf: ' + Object.entries(r).map(([k, v]) => `${k}=${v}`).join(', '));
    } catch (e) {
      setError(errorMessage(e));
    }
  };
  const labels: Record<string, string> = { limits: 'Limits', retention: 'Aufbewahrungsfristen (Tage)', system: 'System', security: 'Sicherheit', notifications: 'Benachrichtigungen', text: 'Öffentliche Texte' };
  if (!settings.data) return <Loading />;
  return (
    <>
      <h1>Systemkonfiguration</h1>
      <Alert kind="ok">{msg}</Alert>
      <Alert kind="error">{error}</Alert>
      {Object.entries(groups).map(([group, list]) => (
        <div className="card" key={group}>
          <h2>{labels[group] ?? group}</h2>
          {list.map((s) => {
            const value = changes[s.key] ?? s.value;
            const set = (v: string) => setChanges({ ...changes, [s.key]: v });
            return (
              <div key={s.key}>
                {s.valueType === 'BOOL' ? (
                  <Checkbox checked={value === 'true'} onChange={(v) => set(String(v))}>{s.description ?? s.key} <span className="mono small muted">({s.key})</span></Checkbox>
                ) : (
                  <Field label={<>{s.description ?? s.key} <span className="mono small muted">({s.key})</span></>}>
                    {(id) => s.valueType === 'TEXT'
                      ? <textarea id={id} value={value} onChange={(e) => set(e.target.value)} />
                      : <input id={id} type={s.valueType === 'INT' ? 'number' : 'text'} min={0} value={value} onChange={(e) => set(e.target.value)} />}
                  </Field>
                )}
              </div>
            );
          })}
        </div>
      ))}
      <div className="card">
        <h2>Neuer öffentlicher Text</h2>
        <p className="small muted">Z. B. <span className="mono">text.privacy.de</span> (Datenschutzerklärung) oder <span className="mono">text.imprint.en</span> (Impressum).</p>
        <div className="grid two">
          <Field label="Schlüssel">{(id) => <input id={id} type="text" className="mono" value={newKey} onChange={(e) => setNewKey(e.target.value)} placeholder="text.privacy.de" />}</Field>
          <Field label="Text">{(id) => <textarea id={id} value={newValue} onChange={(e) => setNewValue(e.target.value)} />}</Field>
        </div>
        <button type="button" className="btn secondary small" disabled={!newKey} onClick={() => { void save({ [newKey]: newValue }); setNewKey(''); setNewValue(''); }}>Hinzufügen</button>
      </div>
      <div className="row">
        <button type="button" className="btn" disabled={Object.keys(changes).length === 0} onClick={() => save(changes)}>Änderungen speichern ({Object.keys(changes).length})</button>
        <button type="button" className="btn ghost" onClick={runRetention}>Aufbewahrungslauf jetzt starten</button>
      </div>
    </>
  );
}

interface Template { code: string; language: string; subject: string; body: string }

/** Test des E-Mail-Versands (SMTP-Konfiguration aus der .env). */
function TestMailCard() {
  const [to, setTo] = useState('');
  const [busy, setBusy] = useState(false);
  const [msg, setMsg] = useState('');
  const [error, setError] = useState('');
  const submit = async (e: FormEvent) => {
    e.preventDefault();
    setMsg('');
    setError('');
    setBusy(true);
    try {
      const r = await api<{ sent: boolean; server: string; error?: string }>('/api/admin/test-mail', { method: 'POST', body: { to } });
      if (r.sent) setMsg(`Test-E-Mail an ${to} über ${r.server} versendet. Bitte Posteingang (und Spam-Ordner) prüfen.`);
      else setError(`Versand über ${r.server} fehlgeschlagen: ${r.error ?? 'unbekannter Fehler'}`);
    } catch (err) {
      setError(errorMessage(err));
    } finally {
      setBusy(false);
    }
  };
  return (
    <form className="card" onSubmit={submit} aria-label="E-Mail-Versand testen">
      <h2>E-Mail-Versand testen</h2>
      <p className="muted small">Sendet eine Test-E-Mail mit der aktuellen SMTP-Konfiguration des Servers.</p>
      <Alert kind="ok">{msg}</Alert>
      <Alert kind="error">{error}</Alert>
      <Field label="Empfänger">{(id) => <input id={id} type="email" required maxLength={320} value={to} onChange={(e) => setTo(e.target.value)} />}</Field>
      <button className="btn" type="submit" disabled={busy}>{busy ? 'Wird gesendet …' : 'Test-E-Mail senden'}</button>
    </form>
  );
}

export function TemplatesPage() {
  const templates = useAsync(() => api<Template[]>('/api/admin/email-templates'), []);
  const [selected, setSelected] = useState<Template | null>(null);
  const [error, setError] = useState('');
  const [msg, setMsg] = useState('');
  const save = async (e: FormEvent) => {
    e.preventDefault();
    if (!selected) return;
    setError('');
    try {
      await api(`/api/admin/email-templates/${selected.code}/${selected.language}`, { method: 'PUT', body: { subject: selected.subject, body: selected.body } });
      setMsg('Vorlage gespeichert');
      templates.reload();
    } catch (err) {
      setError(errorMessage(err));
    }
  };
  if (!templates.data) return <Loading />;
  return (
    <>
      <h1>E-Mail-Vorlagen</h1>
      <TestMailCard />
      <p className="muted small">Platzhalter in doppelten geschweiften Klammern, z. B. <span className="mono">{'{{link}}'}</span>, <span className="mono">{'{{item}}'}</span>. Nachrichtentexte aus Konversationen werden aus Datenschutzgründen nie per E-Mail versendet.</p>
      <div className="grid two">
        <div className="card">
          <ul className="list">
            {templates.data.map((t) => (
              <li key={t.code + t.language}>
                <button type="button" className="linkbtn" onClick={() => { setSelected({ ...t }); setMsg(''); }}>{t.code} ({t.language})</button>
                <span className="small muted">{t.subject}</span>
              </li>
            ))}
          </ul>
        </div>
        {selected && (
          <form className="card" onSubmit={save}>
            <h2>{selected.code} ({selected.language})</h2>
            <Alert kind="ok">{msg}</Alert>
            <Alert kind="error">{error}</Alert>
            <Field label="Betreff">{(id) => <input id={id} type="text" value={selected.subject} onChange={(e) => setSelected({ ...selected, subject: e.target.value })} />}</Field>
            <Field label="Text">{(id) => <textarea id={id} rows={14} value={selected.body} onChange={(e) => setSelected({ ...selected, body: e.target.value })} />}</Field>
            <button className="btn" type="submit">Speichern</button>
          </form>
        )}
      </div>
    </>
  );
}

export function SystemMessagePage() {
  const [title, setTitle] = useState('');
  const [message, setMessage] = useState('');
  const [sendEmail, setSendEmail] = useState(false);
  const [msg, setMsg] = useState('');
  const [error, setError] = useState('');
  const submit = async (e: FormEvent) => {
    e.preventDefault();
    if (!window.confirm('Systemnachricht an alle aktiven Benutzer senden?')) return;
    setError('');
    try {
      const r = await api<{ recipients: number }>('/api/admin/system-message', { method: 'POST', body: { title, message, sendEmail } });
      setMsg(`Gesendet an ${r.recipients} Benutzer.`);
      setTitle('');
      setMessage('');
    } catch (err) {
      setError(errorMessage(err));
    }
  };
  return (
    <form className="card narrow" onSubmit={submit}>
      <h1>Systemnachricht</h1>
      <Alert kind="ok">{msg}</Alert>
      <Alert kind="error">{error}</Alert>
      <Field label="Titel">{(id) => <input id={id} type="text" required maxLength={200} value={title} onChange={(e) => setTitle(e.target.value)} />}</Field>
      <Field label="Nachricht">{(id) => <textarea id={id} required maxLength={1000} value={message} onChange={(e) => setMessage(e.target.value)} />}</Field>
      <Checkbox checked={sendEmail} onChange={setSendEmail}>Zusätzlich per E-Mail (nur an Benutzer, die Systemnachrichten per E-Mail wünschen)</Checkbox>
      <button className="btn" type="submit">Senden</button>
    </form>
  );
}

export function AuditPage() {
  const [page, setPage] = useState(0);
  const [action, setAction] = useState('');
  const data = useAsync(() => api<Row[]>(`/api/admin/audit-logs?page=${page}&action=${encodeURIComponent(action)}`), [page, action]);
  return (
    <>
      <h1>Protokoll administrativer Tätigkeiten</h1>
      <div className="row card flat">
        <label className="visually-hidden" htmlFor="a-action">Vorgang</label>
        <input id="a-action" type="search" placeholder="Vorgang filtern, z. B. USER_BLOCK" value={action} onChange={(e) => { setAction(e.target.value); setPage(0); }} style={{ flex: 1 }} className="mono" />
      </div>
      {!data.data ? <Loading /> : (
        <div className="card">
          <DataTable rows={data.data} columns={[
            { key: 'created_at', label: 'Zeit' }, { key: 'actor_email', label: 'Person' }, { key: 'action', label: 'Vorgang' },
            { key: 'target_type', label: 'Objekt' }, { key: 'target_id', label: 'ID' }, { key: 'reason', label: 'Begründung' }, { key: 'details', label: 'Details' },
          ]} />
          <Pager page={page} setPage={setPage} more={data.data.length === 100} />
        </div>
      )}
    </>
  );
}

export function SecurityEventsPage() {
  const [page, setPage] = useState(0);
  const [type, setType] = useState('');
  const data = useAsync(() => api<Row[]>(`/api/admin/security-events?page=${page}&type=${encodeURIComponent(type)}`), [page, type]);
  return (
    <>
      <h1>Sicherheitsereignisse</h1>
      <p className="muted small">Technische Protokolle werden gemäß Aufbewahrungsfrist automatisch gelöscht. IP-Adressen werden nur pseudonymisiert gespeichert.</p>
      <div className="row card flat">
        <label className="visually-hidden" htmlFor="s-type">Ereignis</label>
        <select id="s-type" value={type} onChange={(e) => { setType(e.target.value); setPage(0); }}>
          <option value="">Alle Ereignisse</option>
          {['LOGIN_SUCCESS', 'LOGIN_SUCCESS_MFA', 'LOGIN_FAILED', 'LOGIN_FAILED_UNKNOWN', 'ACCOUNT_TEMP_LOCKED', 'PASSWORD_RESET', 'PASSWORD_CHANGED', 'TOTP_ENABLED', 'TOTP_DISABLED', 'ACTIVATION_FAILED', 'ACCOUNT_BLOCKED', 'DELETION_REQUESTED'].map((x) => <option key={x}>{x}</option>)}
        </select>
      </div>
      {!data.data ? <Loading /> : (
        <div className="card">
          <DataTable rows={data.data} columns={[
            { key: 'created_at', label: 'Zeit' }, { key: 'event_type', label: 'Ereignis' }, { key: 'email', label: 'Benutzer' },
            { key: 'ip_hash', label: 'IP (pseudonymisiert)', render: (r) => <span className="mono small">{String(r.ip_hash ?? '–').substring(0, 12)}</span> },
            { key: 'details', label: 'Details' },
          ]} />
          <Pager page={page} setPage={setPage} more={data.data.length === 100} />
        </div>
      )}
    </>
  );
}

function Pager({ page, setPage, more }: { page: number; setPage: (p: number) => void; more: boolean }) {
  return (
    <div className="row" style={{ marginTop: 12 }}>
      <button type="button" className="btn ghost small" disabled={page === 0} onClick={() => setPage(page - 1)}>← Neuer</button>
      <span className="small">Seite {page + 1}</span>
      <button type="button" className="btn ghost small" disabled={!more} onClick={() => setPage(page + 1)}>Älter →</button>
    </div>
  );
}
