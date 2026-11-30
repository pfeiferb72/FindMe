import { useState, type FormEvent } from 'react';
import { Link } from 'react-router-dom';
import { api, download, errorMessage } from '../../api/client';
import type { Row } from '../../api/types';
import { Alert, Field, Loading, useAsync } from '../../components/ui';
import { askReason, DataTable, StatusChip } from '../common';

export function ItemsPage() {
  const [q, setQ] = useState('');
  const [query, setQuery] = useState('');
  const data = useAsync(() => api<{ items: Row[]; total: number }>(`/api/admin/items?q=${encodeURIComponent(query)}&size=100`), [query]);
  return (
    <>
      <h1>Registrierte Gegenstände</h1>
      <form className="row card flat" onSubmit={(e) => { e.preventDefault(); setQuery(q); }}>
        <label className="visually-hidden" htmlFor="i-q">Suche</label>
        <input id="i-q" type="search" placeholder="Bezeichnung oder E-Mail des Eigentümers" value={q} onChange={(e) => setQ(e.target.value)} style={{ flex: 1 }} />
        <button className="btn" type="submit">Suchen</button>
      </form>
      {!data.data ? <Loading /> : (
        <div className="card">
          <p className="muted small">{data.data.total} Gegenstände</p>
          <DataTable rows={data.data.items} columns={[
            { key: 'id', label: 'ID' }, { key: 'name', label: 'Bezeichnung' }, { key: 'item_type', label: 'Art' },
            { key: 'category', label: 'Kategorie' }, { key: 'lost_status', label: 'Status', render: (r) => <StatusChip value={r.lost_status} /> },
            { key: 'owner_email', label: 'Eigentümer', render: (r) => <Link to={`/users/${r.owner_id}`}>{String(r.owner_email)}</Link> },
            { key: 'qr_codes', label: 'QR' }, { key: 'conversations', label: 'Konv.' }, { key: 'created_at', label: 'Erstellt' }, { key: 'deleted_at', label: 'Gelöscht' },
          ]} />
        </div>
      )}
    </>
  );
}

/** QR-Code-Kennungen prüfen, missbräuchliche Codes deaktivieren (Kap. 7.2). */
export function QrPage() {
  const [q, setQ] = useState('');
  const [rows, setRows] = useState<Row[] | null>(null);
  const [error, setError] = useState('');
  const search = async (e?: FormEvent) => {
    e?.preventDefault();
    setError('');
    try {
      setRows(await api<Row[]>(`/api/admin/qr?q=${encodeURIComponent(q)}`));
    } catch (err) {
      setError(errorMessage(err));
    }
  };
  const act = async (id: unknown, action: 'deactivate' | 'reactivate') => {
    const reason = askReason(action === 'deactivate' ? 'Grund der Deaktivierung:' : 'Grund der Reaktivierung:');
    if (reason === null) return;
    try {
      await api(`/api/admin/qr/${id}/${action}`, { method: 'POST', body: { reason } });
      await search();
    } catch (err) {
      setError(errorMessage(err));
    }
  };
  return (
    <>
      <h1>QR-Code-Verwaltung</h1>
      <form className="row card flat" onSubmit={search}>
        <label className="visually-hidden" htmlFor="qr-q">Kennung</label>
        <input id="qr-q" type="search" placeholder="Kennung, URL oder Code-Nummer" value={q} onChange={(e) => setQ(e.target.value)} style={{ flex: 1 }} className="mono" />
        <button className="btn" type="submit">Prüfen</button>
      </form>
      <Alert kind="error">{error}</Alert>
      {rows && (
        <div className="card">
          <DataTable rows={rows} empty="Keine Kennung gefunden." columns={[
            { key: 'id', label: 'Nr.' }, { key: 'token', label: 'Kennung', render: (r) => <span className="mono">{String(r.token)}</span> },
            { key: 'status', label: 'Status', render: (r) => <StatusChip value={r.status} /> },
            { key: 'item_name', label: 'Gegenstand' },
            { key: 'owner_email', label: 'Eigentümer', render: (r) => (r.owner_id ? <Link to={`/users/${r.owner_id}`}>{String(r.owner_email)}</Link> : '–') },
            { key: 'scan_count', label: 'Aufrufe' }, { key: 'conversations', label: 'Konv.' }, { key: 'reports', label: 'Meldungen' },
            { key: 'stock_batch_id', label: 'Charge' }, { key: 'activation_failed_attempts', label: 'Fehlversuche Aktivierung' },
            { key: 'deactivated_reason', label: 'Deaktivierungsgrund' },
            { key: 'actions', label: 'Aktionen', render: (r) => r.status === 'DEACTIVATED'
              ? <button type="button" className="btn ghost small" onClick={() => act(r.id, 'reactivate')}>Reaktivieren</button>
              : <button type="button" className="btn danger small" onClick={() => act(r.id, 'deactivate')}>Deaktivieren</button> },
          ]} />
        </div>
      )}
    </>
  );
}

/** Generierung von QR-Codes auf Vorrat mit separatem Aktivierungsschlüssel. */
export function StockPage() {
  const batches = useAsync(() => api<Row[]>('/api/admin/qr-stock'), []);
  const [quantity, setQuantity] = useState(50);
  const [itemType, setItemType] = useState('FINDME');
  const [labelSize, setLabelSize] = useState('SMALL');
  const [language, setLanguage] = useState('de');
  const [note, setNote] = useState('');
  const [error, setError] = useState('');
  const [msg, setMsg] = useState('');
  const [busy, setBusy] = useState(false);
  const generate = async (e: FormEvent) => {
    e.preventDefault();
    setBusy(true);
    setError('');
    setMsg('');
    try {
      await download('/api/admin/qr-stock', 'findme-charge.zip', { method: 'POST', body: { quantity, itemType, labelSize, language, note } });
      setMsg('Charge erzeugt. Die ZIP-Datei enthält die Aktivierungsschlüssel – diese können nicht erneut erzeugt werden.');
      batches.reload();
    } catch (err) {
      setError(errorMessage(err));
    } finally {
      setBusy(false);
    }
  };
  const deactivate = async (id: unknown) => {
    const reason = askReason('Grund für die Sperrung aller unaktivierten Codes dieser Charge:');
    if (reason === null) return;
    try {
      await api(`/api/admin/qr-stock/${id}/deactivate`, { method: 'POST', body: { reason } });
      batches.reload();
    } catch (err) {
      setError(errorMessage(err));
    }
  };
  return (
    <>
      <h1>QR-Codes auf Vorrat</h1>
      <form className="card" onSubmit={generate}>
        <h2>Neue Charge</h2>
        <Alert kind="ok">{msg}</Alert>
        <Alert kind="error">{error}</Alert>
        <div className="grid two">
          <Field label="Anzahl (1–1000)">{(id) => <input id={id} type="number" min={1} max={1000} value={quantity} onChange={(e) => setQuantity(Number(e.target.value))} />}</Field>
          <Field label="Art">{(id) => <select id={id} value={itemType} onChange={(e) => setItemType(e.target.value)}><option value="FINDME">FindMe</option><option value="CONTACTME">ContactMe</option></select>}</Field>
          <Field label="Etikettengröße">{(id) => <select id={id} value={labelSize} onChange={(e) => setLabelSize(e.target.value)}><option value="SMALL">Klein</option><option value="MEDIUM">Mittel</option><option value="LARGE">Groß</option></select>}</Field>
          <Field label="Sprache der Aufkleber">{(id) => <select id={id} value={language} onChange={(e) => setLanguage(e.target.value)}><option value="de">Deutsch</option><option value="en">Englisch</option></select>}</Field>
        </div>
        <Field label="Notiz (z. B. Produktionsauftrag)">{(id) => <input id={id} type="text" maxLength={500} value={note} onChange={(e) => setNote(e.target.value)} />}</Field>
        <button className="btn" type="submit" disabled={busy}>{busy ? 'Wird erzeugt …' : 'Charge erzeugen und herunterladen'}</button>
      </form>
      <div className="card">
        <h2>Chargen</h2>
        {!batches.data ? <Loading /> : (
          <DataTable rows={batches.data} columns={[
            { key: 'id', label: 'Charge' }, { key: 'item_type', label: 'Art' }, { key: 'quantity', label: 'Anzahl' },
            { key: 'assigned', label: 'Aktiviert' }, { key: 'unassigned', label: 'Frei' }, { key: 'note', label: 'Notiz' },
            { key: 'created_by', label: 'Erstellt von' }, { key: 'created_at', label: 'Erstellt' },
            { key: 'actions', label: '', render: (r) => Number(r.unassigned) > 0 ? <button type="button" className="btn ghost small" onClick={() => deactivate(r.id)}>Freie sperren</button> : null },
          ]} />
        )}
      </div>
    </>
  );
}
