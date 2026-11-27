import { useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { api, errorMessage } from '../../api/client';
import type { Row } from '../../api/types';
import { Alert, Field, Loading, useAsync } from '../../components/ui';
import { useAuth } from '../../lib/auth';
import { askReason, DataTable, fmt, fmtDate, StatusChip } from '../common';

const REASONS: Record<string, string> = {
  SPAM: 'Spam', HARASSMENT: 'Belästigung', FRAUD: 'Betrug', ILLEGAL: 'Rechtswidrig', PRIVACY: 'Privatsphäre', OTHER: 'Sonstiges',
};

export function ReportsPage() {
  const navigate = useNavigate();
  const [status, setStatus] = useState('OPEN');
  const data = useAsync(() => api<Row[]>(`/api/admin/moderation/reports?status=${status}`), [status]);
  return (
    <>
      <h1>Missbrauchsmeldungen</h1>
      <div className="row" style={{ marginBottom: 12 }} role="group" aria-label="Status">
        {['OPEN', 'IN_REVIEW', 'RESOLVED', 'REJECTED', 'ALL'].map((s) => (
          <button key={s} type="button" className={`btn small ${status === s ? '' : 'ghost'}`} aria-pressed={status === s} onClick={() => setStatus(s)}>{s}</button>
        ))}
      </div>
      {!data.data ? <Loading /> : (
        <div className="card">
          <DataTable rows={data.data} onRowClick={(r) => navigate(`/reports/${r.id}`)} columns={[
            { key: 'id', label: 'Nr.' }, { key: 'created_at', label: 'Eingang' },
            { key: 'reason', label: 'Grund', render: (r) => REASONS[String(r.reason)] ?? String(r.reason) },
            { key: 'reporter_kind', label: 'Meldende Stelle' }, { key: 'item_name', label: 'Gegenstand' },
            { key: 'owner_email', label: 'Eigentümer' }, { key: 'status', label: 'Status', render: (r) => <StatusChip value={r.status} /> },
            { key: 'assigned_to', label: 'Bearbeitung' },
          ]} />
        </div>
      )}
    </>
  );
}

export function ReportDetailPage() {
  const { id = '' } = useParams();
  const { session } = useAuth();
  const isAdmin = !!session?.mfaVerified && session.roles.includes('ADMIN');
  const report = useAsync(() => api<Row>(`/api/admin/moderation/reports/${id}`), [id]);
  const [note, setNote] = useState('');
  const [messages, setMessages] = useState<Row[] | null>(null);
  const [error, setError] = useState('');
  const [msg, setMsg] = useState('');

  if (report.error) return <Alert kind="error">{errorMessage(report.error)}</Alert>;
  if (!report.data) return <Loading />;
  const r = report.data;

  const run = async (fn: () => Promise<unknown>, ok: string) => {
    setError('');
    setMsg('');
    try {
      await fn();
      setMsg(ok);
      report.reload();
    } catch (e) {
      setError(errorMessage(e));
    }
  };
  const access = () => {
    const reason = askReason('Zweck des Zugriffs auf die gemeldete Konversation (wird protokolliert, mind. 10 Zeichen):');
    if (reason === null) return;
    void run(async () => {
      const res = await api<{ messages: Row[] }>(`/api/admin/moderation/reports/${id}/access`, { method: 'POST', body: { reason } });
      setMessages(res.messages);
    }, 'Zugriff protokolliert');
  };
  const action = (a: string, label: string) => {
    const reason = askReason(`Begründung für „${label}“:`);
    if (reason === null) return;
    void run(() => api(`/api/admin/moderation/reports/${id}/actions`, { method: 'POST', body: { action: a, reason } }), `${label} durchgeführt`);
  };

  return (
    <>
      <p><Link to="/reports">← Meldungen</Link></p>
      <h1>Meldung #{String(r.id)} <StatusChip value={r.status} /></h1>
      <Alert kind="ok">{msg}</Alert>
      <Alert kind="error">{error}</Alert>
      <div className="grid two">
        <div className="card">
          <h2>Angaben</h2>
          <table><tbody>
            {[
              ['Grund', REASONS[String(r.reason)] ?? r.reason], ['Details', r.details], ['Meldende Stelle', r.reporter_kind],
              ['Eingang', fmtDate(r.created_at)], ['Gegenstand', r.item_name], ['Eigentümer', r.owner_email],
              ['Status Eigentümer', r.owner_status], ['QR-Code', r.qr_token], ['Status QR-Code', r.qr_status],
              ['Konversation', r.conversation_id ? `#${r.conversation_id} (${r.conversation_status}, ${r.message_count} Nachrichten)` : null],
              ['Gemeldete Nachricht', r.message_id], ['Ergebnis', r.resolution_note],
            ].map(([k, v]) => <tr key={String(k)}><th scope="row">{String(k)}</th><td style={{ whiteSpace: 'pre-wrap' }}>{fmt(v)}</td></tr>)}
          </tbody></table>
        </div>
        <div className="card">
          <h2>Bearbeitung</h2>
          <Field label="Ergebnis / Notiz">{(fid) => <textarea id={fid} value={note} onChange={(e) => setNote(e.target.value)} maxLength={2000} />}</Field>
          <div className="row">
            <button type="button" className="btn ghost small" onClick={() => run(() => api(`/api/admin/moderation/reports/${id}`, { method: 'PATCH', body: { status: 'IN_REVIEW', assignToMe: true, resolutionNote: note || undefined } }), 'Übernommen')}>Übernehmen</button>
            <button type="button" className="btn small" onClick={() => run(() => api(`/api/admin/moderation/reports/${id}`, { method: 'PATCH', body: { status: 'RESOLVED', resolutionNote: note } }), 'Erledigt')}>Erledigt</button>
            <button type="button" className="btn ghost small" onClick={() => run(() => api(`/api/admin/moderation/reports/${id}`, { method: 'PATCH', body: { status: 'REJECTED', resolutionNote: note } }), 'Abgelehnt')}>Ablehnen</button>
          </div>
          <h3 style={{ marginTop: 16 }}>Maßnahmen</h3>
          <div className="row">
            {r.qr_code_id ? <button type="button" className="btn danger small" onClick={() => action('DEACTIVATE_QR', 'QR-Code deaktivieren')}>QR-Code deaktivieren</button> : null}
            {r.conversation_id ? <button type="button" className="btn ghost small" onClick={() => action('CLOSE_CONVERSATION', 'Konversation schließen')}>Konversation schließen</button> : null}
            {isAdmin && r.item_id ? <button type="button" className="btn danger small" onClick={() => action('BLOCK_OWNER', 'Eigentümer sperren')}>Eigentümer sperren</button> : null}
          </div>
          {r.conversation_id ? (
            <>
              <h3 style={{ marginTop: 16 }}>Gemeldete Konversation</h3>
              <p className="small muted">Private Nachrichten werden nicht routinemäßig eingesehen. Der Zugriff ist zweckgebunden und wird vollständig protokolliert.</p>
              <button type="button" className="btn secondary small" onClick={access}>Konversation zweckgebunden einsehen</button>
            </>
          ) : null}
        </div>
      </div>
      {messages && (
        <div className="card">
          <h2>Nachrichtenverlauf</h2>
          <DataTable rows={messages} columns={[
            { key: 'created_at', label: 'Zeit' }, { key: 'sender', label: 'Absender' },
            { key: 'body', label: 'Nachricht', render: (m) => <span style={{ whiteSpace: 'pre-wrap', fontWeight: m.id === r.message_id || m.reported ? 700 : 400 }}>{fmt(m.body)}</span> },
            { key: 'attachments', label: 'Bilder' }, { key: 'reported', label: 'Gemeldet' },
          ]} />
        </div>
      )}
      <div className="card">
        <h2>Zugriffs- und Bearbeitungsprotokoll</h2>
        <DataTable rows={(r.accessLog as Row[]) ?? []} columns={[
          { key: 'created_at', label: 'Zeit' }, { key: 'actor_email', label: 'Person' }, { key: 'action', label: 'Vorgang' }, { key: 'reason', label: 'Begründung' },
        ]} />
      </div>
    </>
  );
}
