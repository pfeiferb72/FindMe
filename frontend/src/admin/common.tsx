import type { ReactNode } from 'react';
import type { Row } from '../api/types';
import { toIso } from '../lib/format';

export function fmt(value: unknown): string {
  if (value === null || value === undefined || value === '') {
    return '–';
  }
  if (typeof value === 'boolean') {
    return value ? 'ja' : 'nein';
  }
  if (typeof value === 'string' && /^\d{4}-\d{2}-\d{2}T/.test(value)) {
    return new Date(value).toLocaleString('de-AT', { dateStyle: 'short', timeStyle: 'short' });
  }
  return String(value);
}

export function fmtDate(value: unknown): string {
  const iso = toIso(value);
  return iso ? fmt(iso) : '–';
}

export interface Column {
  key: string;
  label: string;
  render?: (row: Row) => ReactNode;
}

/** Einfache, barrierearme Tabelle für Verwaltungsansichten. */
export function DataTable({ rows, columns, onRowClick, empty = 'Keine Einträge.' }: {
  rows: Row[];
  columns: Column[];
  onRowClick?: (row: Row) => void;
  empty?: string;
}) {
  if (rows.length === 0) {
    return <p className="muted">{empty}</p>;
  }
  return (
    <div className="table-wrap">
      <table>
        <thead>
          <tr>{columns.map((c) => <th key={c.key} scope="col">{c.label}</th>)}</tr>
        </thead>
        <tbody>
          {rows.map((r, i) => (
            <tr key={String(r.id ?? i)} className={onRowClick ? 'clickable' : ''} onClick={onRowClick ? () => onRowClick(r) : undefined}
              tabIndex={onRowClick ? 0 : undefined} onKeyDown={onRowClick ? (e) => { if (e.key === 'Enter') onRowClick(r); } : undefined}>
              {columns.map((c) => <td key={c.key}>{c.render ? c.render(r) : (c.key.endsWith('_at') ? fmtDate(r[c.key]) : fmt(r[c.key]))}</td>)}
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}

export function StatusChip({ value }: { value: unknown }) {
  return <span className={`chip ${String(value)}`}>{String(value ?? '–')}</span>;
}

/** Fragt eine Begründung ab – Pflicht für protokollierte Eingriffe. */
export function askReason(question: string, required = true): string | null {
  const r = window.prompt(question);
  if (r === null) {
    return null;
  }
  if (required && !r.trim()) {
    window.alert('Eine Begründung ist erforderlich.');
    return null;
  }
  return r.trim();
}
