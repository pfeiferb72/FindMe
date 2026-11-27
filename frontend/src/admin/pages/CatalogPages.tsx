import { useState, type ReactNode } from 'react';
import { api, errorMessage } from '../../api/client';
import type { Row } from '../../api/types';
import { Alert, Loading, useAsync } from '../../components/ui';
import { formatPrice } from '../../lib/format';

/** Tarife (Kap. 12) – ohne Zahlungsabwicklung in Version 1. */
export function PlansPage() {
  const plans = useAsync(() => api<Row[]>('/api/admin/plans'), []);
  const [error, setError] = useState('');
  const [edit, setEdit] = useState<Row | null>(null);
  const save = async () => {
    if (!edit) return;
    setError('');
    const body = {
      code: edit.code, name: edit.name, priceCents: Number(edit.priceCents), currency: edit.currency, billingPeriod: edit.billingPeriod,
      maxItems: Number(edit.maxItems), maxQrPerItem: Number(edit.maxQrPerItem), features: edit.features,
      active: Boolean(edit.active), publicVisible: Boolean(edit.publicVisible), sortOrder: Number(edit.sortOrder),
    };
    try {
      await api(edit.id ? `/api/admin/plans/${edit.id}` : '/api/admin/plans', { method: edit.id ? 'PATCH' : 'POST', body });
      setEdit(null);
      plans.reload();
    } catch (e) {
      setError(errorMessage(e));
    }
  };
  const input = (k: string, type = 'text') => (
    <td><input aria-label={k} type={type} value={String(edit?.[k] ?? '')} onChange={(e) => setEdit({ ...edit!, [k]: e.target.value })} disabled={k === 'code' && !!edit?.id} /></td>
  );
  return (
    <>
      <h1>Tarife und Abonnements</h1>
      <p className="muted">Unverbindliches Tarifmodell. Ein Bezahlsystem ist in Version 1 nicht angebunden; Tarife werden in der Benutzerverwaltung zugewiesen.</p>
      <Alert kind="error">{error}</Alert>
      {!plans.data ? <Loading /> : (
        <div className="card table-wrap">
          <table>
            <thead><tr><th>Code</th><th>Name</th><th>Preis (Cent)</th><th>Währung</th><th>Periode</th><th>Max. Gegenstände</th><th>QR je Gegenstand</th><th>Leistungen (;-getrennt)</th><th>Aktiv</th><th>Öffentlich</th><th>Sortierung</th><th /></tr></thead>
            <tbody>
              {plans.data.map((p) => edit && edit.id === p.id ? (
                <tr key={String(p.id)}>
                  {input('code')}{input('name')}{input('priceCents', 'number')}{input('currency')}{input('billingPeriod')}{input('maxItems', 'number')}{input('maxQrPerItem', 'number')}{input('features')}
                  <td><input aria-label="aktiv" type="checkbox" checked={Boolean(edit.active)} onChange={(e) => setEdit({ ...edit, active: e.target.checked })} /></td>
                  <td><input aria-label="öffentlich" type="checkbox" checked={Boolean(edit.publicVisible)} onChange={(e) => setEdit({ ...edit, publicVisible: e.target.checked })} /></td>
                  {input('sortOrder', 'number')}
                  <td><button type="button" className="btn small" onClick={save}>Speichern</button></td>
                </tr>
              ) : (
                <tr key={String(p.id)}>
                  <td>{String(p.code)}</td><td>{String(p.name)}</td><td>{formatPrice(Number(p.priceCents), String(p.currency), 'de')}</td><td>{String(p.currency)}</td>
                  <td>{String(p.billingPeriod)}</td><td>{String(p.maxItems)}</td><td>{String(p.maxQrPerItem)}</td><td className="small">{String(p.features)}</td>
                  <td>{p.active ? 'ja' : 'nein'}</td><td>{p.publicVisible ? 'ja' : 'nein'}</td><td>{String(p.sortOrder)}</td>
                  <td><button type="button" className="btn ghost small" onClick={() => setEdit({ ...p })}>Bearbeiten</button></td>
                </tr>
              ))}
              {edit && !edit.id && (
                <tr>
                  {input('code')}{input('name')}{input('priceCents', 'number')}{input('currency')}{input('billingPeriod')}{input('maxItems', 'number')}{input('maxQrPerItem', 'number')}{input('features')}
                  <td><input aria-label="aktiv" type="checkbox" checked={Boolean(edit.active)} onChange={(e) => setEdit({ ...edit, active: e.target.checked })} /></td>
                  <td><input aria-label="öffentlich" type="checkbox" checked={Boolean(edit.publicVisible)} onChange={(e) => setEdit({ ...edit, publicVisible: e.target.checked })} /></td>
                  {input('sortOrder', 'number')}
                  <td><button type="button" className="btn small" onClick={save}>Anlegen</button></td>
                </tr>
              )}
            </tbody>
          </table>
          {!edit && <button type="button" className="btn small" style={{ marginTop: 12 }} onClick={() => setEdit({ code: '', name: '', priceCents: 0, currency: 'EUR', billingPeriod: 'MONTH', maxItems: 10, maxQrPerItem: 3, features: '', active: true, publicVisible: true, sortOrder: 100 })}>Neuer Tarif</button>}
        </div>
      )}
    </>
  );
}

function EditRowWrapper({ children }: { children: ReactNode }) {
  return <>{children}</>;
}

export function CategoriesPage() {
  const cats = useAsync(() => api<Row[]>('/api/admin/categories'), []);
  const [error, setError] = useState('');
  const [edit, setEdit] = useState<Row | null>(null);
  const save = async () => {
    if (!edit) return;
    setError('');
    try {
      await api(edit.id ? `/api/admin/categories/${edit.id}` : '/api/admin/categories', {
        method: edit.id ? 'PATCH' : 'POST',
        body: { code: edit.code, nameDe: edit.nameDe, nameEn: edit.nameEn, sortOrder: Number(edit.sortOrder), active: Boolean(edit.active) },
      });
      setEdit(null);
      cats.reload();
    } catch (e) {
      setError(errorMessage(e));
    }
  };
  const input = (k: string, type = 'text') => (
    <td><input aria-label={k} type={type} value={String(edit?.[k] ?? '')} onChange={(e) => setEdit({ ...edit!, [k]: e.target.value })} disabled={k === 'code' && !!edit?.id} /></td>
  );
  const editRow = (label: string) => (
    <tr>
      {input('code')}{input('nameDe')}{input('nameEn')}{input('sortOrder', 'number')}
      <td><input aria-label="aktiv" type="checkbox" checked={Boolean(edit?.active)} onChange={(e) => setEdit({ ...edit!, active: e.target.checked })} /></td>
      <td><button type="button" className="btn small" onClick={save}>{label}</button></td>
    </tr>
  );
  return (
    <>
      <h1>Kategorien</h1>
      <p className="muted">Deaktivierte Kategorien können für neue Gegenstände nicht mehr gewählt werden; bestehende Zuordnungen bleiben erhalten.</p>
      <Alert kind="error">{error}</Alert>
      {!cats.data ? <Loading /> : (
        <div className="card table-wrap">
          <table>
            <thead><tr><th>Code</th><th>Deutsch</th><th>Englisch</th><th>Sortierung</th><th>Aktiv</th><th /></tr></thead>
            <tbody>
              {cats.data.map((c) => edit && edit.id === c.id ? <EditRowWrapper key={String(c.id)}>{editRow('Speichern')}</EditRowWrapper> : (
                <tr key={String(c.id)}>
                  <td className="mono">{String(c.code)}</td><td>{String(c.nameDe)}</td><td>{String(c.nameEn)}</td><td>{String(c.sortOrder)}</td><td>{c.active ? 'ja' : 'nein'}</td>
                  <td><button type="button" className="btn ghost small" onClick={() => setEdit({ ...c })}>Bearbeiten</button></td>
                </tr>
              ))}
              {edit && !edit.id && editRow('Anlegen')}
            </tbody>
          </table>
          {!edit && <button type="button" className="btn small" style={{ marginTop: 12 }} onClick={() => setEdit({ code: '', nameDe: '', nameEn: '', sortOrder: 500, active: true })}>Neue Kategorie</button>}
        </div>
      )}
    </>
  );
}
