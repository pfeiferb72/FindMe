import { useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { api, download, errorMessage } from '../../api/client';
import type { Row } from '../../api/types';
import { Alert, Checkbox, Loading, useAsync } from '../../components/ui';
import { askReason, DataTable, fmt, fmtDate, StatusChip } from '../common';

export function UsersPage() {
  const navigate = useNavigate();
  const [q, setQ] = useState('');
  const [status, setStatus] = useState('');
  const [role, setRole] = useState('');
  const [page, setPage] = useState(0);
  const [query, setQuery] = useState({ q: '', status: '', role: '' });
  const data = useAsync(() => api<{ items: Row[]; total: number }>(`/api/admin/users?q=${encodeURIComponent(query.q)}&status=${query.status}&role=${query.role}&page=${page}&size=50`), [query, page]);
  return (
    <>
      <h1>Benutzerverwaltung</h1>
      <form className="row card flat" onSubmit={(e) => { e.preventDefault(); setPage(0); setQuery({ q, status, role }); }}>
        <label className="visually-hidden" htmlFor="u-q">Suche</label>
        <input id="u-q" type="search" placeholder="E-Mail, Name oder ID" value={q} onChange={(e) => setQ(e.target.value)} style={{ flex: 2, minWidth: 200 }} />
        <label className="visually-hidden" htmlFor="u-s">Status</label>
        <select id="u-s" value={status} onChange={(e) => setStatus(e.target.value)} style={{ flex: 1, minWidth: 150 }}>
          <option value="">Alle Status</option>
          {['ACTIVE', 'PENDING_VERIFICATION', 'DEACTIVATED', 'BLOCKED', 'DELETION_REQUESTED'].map((s) => <option key={s}>{s}</option>)}
        </select>
        <label className="visually-hidden" htmlFor="u-r">Rolle</label>
        <select id="u-r" value={role} onChange={(e) => setRole(e.target.value)} style={{ flex: 1, minWidth: 120 }}>
          <option value="">Alle Rollen</option>
          {['USER', 'MODERATOR', 'ADMIN'].map((r) => <option key={r}>{r}</option>)}
        </select>
        <button className="btn" type="submit">Suchen</button>
      </form>
      {data.error ? <Alert kind="error">{errorMessage(data.error)}</Alert> : null}
      {!data.data ? <Loading /> : (
        <div className="card">
          <p className="muted small">{data.data.total} Benutzer</p>
          <DataTable rows={data.data.items} onRowClick={(r) => navigate(`/users/${r.id}`)} columns={[
            { key: 'id', label: 'ID' },
            { key: 'email', label: 'E-Mail' },
            { key: 'name', label: 'Name', render: (r) => [r.first_name, r.last_name].filter(Boolean).join(' ') || '–' },
            { key: 'status', label: 'Status', render: (r) => <StatusChip value={r.status} /> },
            { key: 'roles', label: 'Rollen' },
            { key: 'plan', label: 'Tarif' },
            { key: 'items', label: 'Gegenstände' },
            { key: 'created_at', label: 'Registriert' },
            { key: 'last_login_at', label: 'Letzte Anmeldung' },
          ]} />
          <div className="row" style={{ marginTop: 12 }}>
            <button type="button" className="btn ghost small" disabled={page === 0} onClick={() => setPage((p) => p - 1)}>← Zurück</button>
            <span className="small">Seite {page + 1}</span>
            <button type="button" className="btn ghost small" disabled={(page + 1) * 50 >= data.data.total} onClick={() => setPage((p) => p + 1)}>Weiter →</button>
          </div>
        </div>
      )}
    </>
  );
}

export function UserDetailPage() {
  const { id = '' } = useParams();
  const user = useAsync(() => api<Row>(`/api/admin/users/${id}`), [id]);
  const plans = useAsync(() => api<Row[]>('/api/admin/plans'), []);
  const [error, setError] = useState('');
  const [msg, setMsg] = useState('');
  const [roles, setRoles] = useState<string[] | null>(null);
  const [limit, setLimit] = useState('');

  if (user.error) return <Alert kind="error">{errorMessage(user.error)}</Alert>;
  if (!user.data) return <Loading />;
  const u = user.data;
  const currentRoles = roles ?? String(u.roles ?? '').split(',').filter(Boolean);

  const run = async (fn: () => Promise<unknown>, ok: string) => {
    setError('');
    setMsg('');
    try {
      await fn();
      setMsg(ok);
      user.reload();
    } catch (e) {
      setError(errorMessage(e));
    }
  };
  const status = (action: string) => {
    const reason = askReason(`Begründung für „${action}“:`, action === 'BLOCK');
    if (reason === null) return;
    void run(() => api(`/api/admin/users/${id}/status`, { method: 'POST', body: { action, reason } }), 'Status geändert');
  };

  return (
    <>
      <p><Link to="/users">← Benutzer</Link></p>
      <h1>{String(u.email)} <StatusChip value={u.status} /></h1>
      <Alert kind="ok">{msg}</Alert>
      <Alert kind="error">{error}</Alert>
      <div className="grid two">
        <div className="card">
          <h2>Konto</h2>
          <table><tbody>
            {[
              ['ID', u.id], ['Name', [u.first_name, u.last_name].filter(Boolean).join(' ')], ['E-Mail bestätigt', fmtDate(u.email_verified_at)],
              ['2FA', u.totp_enabled], ['Tarif', u.plan], ['Individuelles Limit', u.item_limit_override], ['Registriert', fmtDate(u.created_at)],
              ['Letzte Anmeldung', fmtDate(u.last_login_at)], ['Sperrgrund', u.blocked_reason], ['Löschung beantragt', fmtDate(u.deletion_requested_at)],
              ['QR-Codes', u.qrCodes], ['Konversationen', u.conversations], ['Meldungen gegen Gegenstände', u.reportsAgainst],
            ].map(([k, v]) => <tr key={String(k)}><th scope="row">{String(k)}</th><td>{fmt(v)}</td></tr>)}
          </tbody></table>
          <div className="row" style={{ marginTop: 12 }}>
            <button type="button" className="btn small" onClick={() => status('ACTIVATE')}>Aktivieren</button>
            <button type="button" className="btn ghost small" onClick={() => status('DEACTIVATE')}>Deaktivieren</button>
            <button type="button" className="btn danger small" onClick={() => status('BLOCK')}>Sperren</button>
            <button type="button" className="btn ghost small" onClick={() => run(() => api(`/api/admin/users/${id}/sessions/revoke`, { method: 'POST' }), 'Sitzungen beendet')}>Sitzungen beenden</button>
          </div>
        </div>
        <div className="card">
          <h2>Rollen</h2>
          {['MODERATOR', 'ADMIN'].map((r) => (
            <Checkbox key={r} checked={currentRoles.includes(r)} onChange={(v) => setRoles(v ? [...currentRoles, r] : currentRoles.filter((x) => x !== r))}>{r}</Checkbox>
          ))}
          <button type="button" className="btn small" onClick={() => {
            const reason = askReason('Begründung für die Rollenänderung:');
            if (reason !== null) void run(() => api(`/api/admin/users/${id}/roles`, { method: 'PUT', body: { roles: currentRoles, reason } }), 'Rollen gespeichert (Sitzungen des Benutzers wurden beendet)');
          }}>Rollen speichern</button>
          <h2 style={{ marginTop: 20 }}>Limits und Tarif</h2>
          <div className="row">
            <label className="visually-hidden" htmlFor="limit">Gegenstandslimit</label>
            <input id="limit" type="number" min={0} placeholder="Individuelles Gegenstandslimit" value={limit} onChange={(e) => setLimit(e.target.value)} style={{ flex: 1 }} />
            <button type="button" className="btn small" onClick={() => run(() => api(`/api/admin/users/${id}/limits`, { method: 'PATCH', body: { itemLimitOverride: Number(limit), clearOverride: false, reason: 'Limitanpassung' } }), 'Limit gespeichert')} disabled={limit === ''}>Setzen</button>
            <button type="button" className="btn ghost small" onClick={() => run(() => api(`/api/admin/users/${id}/limits`, { method: 'PATCH', body: { clearOverride: true, reason: 'Limit zurückgesetzt' } }), 'Limit entfernt')}>Entfernen</button>
          </div>
          <div className="row" style={{ marginTop: 8 }}>
            <label className="visually-hidden" htmlFor="plan">Tarif</label>
            <select id="plan" defaultValue={String(u.plan ?? '')} onChange={(e) => { const planCode = e.target.value; void run(() => api(`/api/admin/users/${id}/limits`, { method: 'PATCH', body: { planCode, clearOverride: false, reason: 'Tarifwechsel' } }), 'Tarif geändert'); }}>
              {(plans.data ?? []).map((p) => <option key={String(p.code)} value={String(p.code)}>{String(p.name)}</option>)}
            </select>
          </div>
          <h2 style={{ marginTop: 20 }}>Datenschutzanfragen</h2>
          <div className="row">
            <button type="button" className="btn secondary small" onClick={() => {
              const reason = askReason('Anlass der Auskunft (z. B. Ticketnummer):');
              if (reason !== null) void run(() => download(`/api/admin/users/${id}/export`, `findme-export-${id}.json`, { method: 'POST', body: { reason } }), 'Export erstellt');
            }}>Datenauskunft exportieren</button>
            <button type="button" className="btn danger small" onClick={() => {
              const reason = askReason('Begründung für die Kontolöschung:');
              if (reason !== null && window.confirm('Konto wirklich löschen?')) void run(() => api(`/api/admin/users/${id}/delete`, { method: 'POST', body: { reason } }), 'Löschung ausgelöst');
            }}>Konto löschen</button>
          </div>
        </div>
      </div>
      <div className="card">
        <h2>Gegenstände</h2>
        <DataTable rows={(u.items as Row[]) ?? []} columns={[
          { key: 'id', label: 'ID' }, { key: 'name', label: 'Bezeichnung' }, { key: 'item_type', label: 'Art' },
          { key: 'lost_status', label: 'Status', render: (r) => <StatusChip value={r.lost_status} /> },
          { key: 'active', label: 'Aktiv' }, { key: 'qr_codes', label: 'QR-Codes' }, { key: 'created_at', label: 'Erstellt' },
        ]} />
      </div>
      <div className="card">
        <h2>Sicherheitsereignisse (letzte 20)</h2>
        <DataTable rows={(u.securityEvents as Row[]) ?? []} columns={[
          { key: 'created_at', label: 'Zeitpunkt' }, { key: 'event_type', label: 'Ereignis' }, { key: 'details', label: 'Details' },
        ]} />
      </div>
    </>
  );
}
