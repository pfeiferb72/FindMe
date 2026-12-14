import { useEffect, useId, useRef, useState, type ReactNode } from 'react';
import { useI18n, type Lang } from '../lib/i18n';

export function Alert({ kind = 'info', children }: { kind?: 'info' | 'ok' | 'error' | 'warn'; children: ReactNode }) {
  if (!children) {
    return null;
  }
  return (
    <div className={`alert ${kind}`} role={kind === 'error' ? 'alert' : 'status'}>
      {children}
    </div>
  );
}

export function Field({ label, hint, error, children, id }: { label: ReactNode; hint?: ReactNode; error?: string; children: (id: string) => ReactNode; id?: string }) {
  const generated = useId();
  const fieldId = id ?? generated;
  return (
    <div className="field">
      <label htmlFor={fieldId}>{label}</label>
      {children(fieldId)}
      {hint && <div className="hint" id={fieldId + '-hint'}>{hint}</div>}
      {error && <div className="error-text">{error}</div>}
    </div>
  );
}

export function Checkbox({ checked, onChange, children, disabled }: { checked: boolean; onChange: (v: boolean) => void; children: ReactNode; disabled?: boolean }) {
  return (
    <label className="check">
      <input type="checkbox" checked={checked} disabled={disabled} onChange={(e) => onChange(e.target.checked)} />
      <span>{children}</span>
    </label>
  );
}

export function Modal({ title, onClose, children }: { title: string; onClose: () => void; children: ReactNode }) {
  const ref = useRef<HTMLDivElement>(null);
  const titleId = useId();
  useEffect(() => {
    const previous = document.activeElement as HTMLElement | null;
    ref.current?.focus();
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') {
        onClose();
      }
    };
    document.addEventListener('keydown', onKey);
    return () => {
      document.removeEventListener('keydown', onKey);
      previous?.focus();
    };
  }, [onClose]);
  return (
    <div className="modal-backdrop" onMouseDown={(e) => e.target === e.currentTarget && onClose()}>
      <div className="modal" role="dialog" aria-modal="true" aria-labelledby={titleId} tabIndex={-1} ref={ref}>
        <div className="row between">
          <h2 id={titleId}>{title}</h2>
          <button type="button" className="btn ghost small" onClick={onClose} aria-label="Schließen">✕</button>
        </div>
        {children}
      </div>
    </div>
  );
}

export function CopyBox({ value, label }: { value: string; label?: string }) {
  const { t } = useI18n();
  const [copied, setCopied] = useState(false);
  const copy = async () => {
    try {
      if (navigator.clipboard?.writeText) {
        await navigator.clipboard.writeText(value);
      } else {
        // Ohne HTTPS gibt es keine Clipboard-API: Fallback über ein temporäres Textfeld
        const area = document.createElement('textarea');
        area.value = value;
        area.setAttribute('readonly', '');
        area.style.position = 'fixed';
        area.style.opacity = '0';
        document.body.appendChild(area);
        area.select();
        const ok = document.execCommand('copy');
        document.body.removeChild(area);
        if (!ok) throw new Error('copy failed');
      }
      setCopied(true);
      setTimeout(() => setCopied(false), 2000);
    } catch {
      setCopied(false);
    }
  };
  return (
    <div className="field">
      {label && <label>{label}</label>}
      <div className="row">
        <input type="text" readOnly value={value} onFocus={(e) => e.currentTarget.select()} aria-label={label ?? value} style={{ flex: 1 }} />
        <button type="button" className="btn secondary small" onClick={copy}>{copied ? t('common.copied') : t('common.copy')}</button>
      </div>
    </div>
  );
}

export function LangSwitch({ languages = ['de', 'en'] }: { languages?: string[] }) {
  const { lang, setLang } = useI18n();
  return (
    <div className="lang-switch" role="group" aria-label="Sprache / Language">
      {languages.filter((l) => l === 'de' || l === 'en').map((l, i) => (
        <span key={l}>
          {i > 0 && <span aria-hidden="true">·</span>}
          <button type="button" aria-pressed={lang === l} onClick={() => setLang(l as Lang)}>{l.toUpperCase()}</button>
        </span>
      ))}
    </div>
  );
}

/** Schaltfläche mit Sicherheitsabfrage. */
export function ConfirmButton({ question, onConfirm, children, className = 'btn ghost small', disabled }: { question: string; onConfirm: () => void | Promise<void>; children: ReactNode; className?: string; disabled?: boolean }) {
  return (
    <button type="button" className={className} disabled={disabled} onClick={() => { if (window.confirm(question)) { void onConfirm(); } }}>
      {children}
    </button>
  );
}

/** Einfaches, zugängliches Balkendiagramm als SVG. */
export function BarChart({ data, label }: { data: { label: string; value: number }[]; label: string }) {
  const max = Math.max(1, ...data.map((d) => d.value));
  const w = 600;
  const h = 160;
  const barW = w / Math.max(1, data.length);
  return (
    <figure style={{ margin: 0 }}>
      <svg className="chart" viewBox={`0 0 ${w} ${h + 20}`} role="img" aria-label={label}>
        {data.map((d, i) => {
          const bh = (d.value / max) * h;
          return (
            <g key={d.label}>
              <rect className="bar" x={i * barW + 2} y={h - bh} width={Math.max(1, barW - 4)} height={bh} rx={2}>
                <title>{`${d.label}: ${d.value}`}</title>
              </rect>
              {(data.length <= 12 || i % Math.ceil(data.length / 8) === 0) && (
                <text x={i * barW + barW / 2} y={h + 14} textAnchor="middle">{d.label}</text>
              )}
            </g>
          );
        })}
      </svg>
      <figcaption className="visually-hidden">
        {data.map((d) => `${d.label}: ${d.value}`).join(', ')}
      </figcaption>
    </figure>
  );
}

export function Loading() {
  const { t } = useI18n();
  return <p className="muted" role="status">{t('common.loading')}</p>;
}

export function useAsync<T>(fn: () => Promise<T>, deps: unknown[]): { data: T | undefined; error: unknown; loading: boolean; reload: () => void } {
  const [data, setData] = useState<T>();
  const [error, setError] = useState<unknown>();
  const [loading, setLoading] = useState(true);
  const [tick, setTick] = useState(0);
  useEffect(() => {
    let active = true;
    setLoading(true);
    fn()
      .then((d) => { if (active) { setData(d); setError(undefined); } })
      .catch((e) => { if (active) { setError(e); } })
      .finally(() => { if (active) { setLoading(false); } });
    return () => { active = false; };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [...deps, tick]);
  return { data, error, loading, reload: () => setTick((x) => x + 1) };
}
