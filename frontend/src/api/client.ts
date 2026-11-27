/** Fehler aus einer RFC-7807-ProblemDetail-Antwort des Backends. */
export class ApiError extends Error {
  readonly status: number;
  readonly code: string;
  readonly fields: Record<string, string>;

  constructor(status: number, code: string, message: string, fields: Record<string, string> = {}) {
    super(message);
    this.status = status;
    this.code = code;
    this.fields = fields;
  }
}

export interface RequestOptions {
  method?: 'GET' | 'POST' | 'PATCH' | 'PUT' | 'DELETE';
  body?: unknown;
  headers?: Record<string, string>;
  signal?: AbortSignal;
}

const SAFE = new Set(['GET', 'HEAD', 'OPTIONS']);

export function readCookie(name: string, source: string = typeof document === 'undefined' ? '' : document.cookie): string | null {
  for (const part of source.split(';')) {
    const [k, ...v] = part.trim().split('=');
    if (k === name) {
      return decodeURIComponent(v.join('='));
    }
  }
  return null;
}

let csrfPromise: Promise<void> | null = null;

/** Stellt sicher, dass das CSRF-Cookie vorhanden ist (wird von jeder API-Antwort gesetzt). */
async function ensureCsrf(): Promise<string> {
  let token = readCookie('XSRF-TOKEN');
  if (!token) {
    csrfPromise ??= fetch('/api/public/config', { credentials: 'same-origin' }).then(() => undefined);
    await csrfPromise;
    csrfPromise = null;
    token = readCookie('XSRF-TOKEN');
  }
  return token ?? '';
}

export async function parseError(res: Response): Promise<ApiError> {
  let code = 'HTTP_' + res.status;
  let message = res.statusText || 'Fehler';
  let fields: Record<string, string> = {};
  try {
    const data = await res.json();
    code = data.code ?? code;
    message = data.detail ?? message;
    fields = data.fields ?? {};
  } catch {
    // keine JSON-Antwort
  }
  return new ApiError(res.status, code, message, fields);
}

async function send(path: string, opts: RequestOptions): Promise<Response> {
  const method = opts.method ?? 'GET';
  const headers: Record<string, string> = { Accept: 'application/json', ...(opts.headers ?? {}) };
  let body: BodyInit | undefined;
  if (opts.body instanceof FormData) {
    body = opts.body;
  } else if (opts.body !== undefined) {
    headers['Content-Type'] = 'application/json';
    body = JSON.stringify(opts.body);
  }
  if (!SAFE.has(method)) {
    headers['X-XSRF-TOKEN'] = await ensureCsrf();
  }
  const res = await fetch(path, { method, headers, body, credentials: 'same-origin', signal: opts.signal });
  if (!res.ok) {
    throw await parseError(res);
  }
  return res;
}

/** JSON-Aufruf gegen die REST-API. */
export async function api<T>(path: string, opts: RequestOptions = {}): Promise<T> {
  const res = await send(path, opts);
  if (res.status === 204 || res.headers.get('Content-Length') === '0') {
    return undefined as T;
  }
  const type = res.headers.get('Content-Type') ?? '';
  if (!type.includes('json')) {
    return undefined as T;
  }
  return (await res.json()) as T;
}

/** Lädt eine Datei (PDF, PNG, ZIP …) und startet den Download im Browser. */
export async function download(path: string, fallbackName: string, opts: RequestOptions = {}): Promise<void> {
  const res = await send(path, opts);
  const blob = await res.blob();
  const disposition = res.headers.get('Content-Disposition') ?? '';
  const match = /filename="([^"]+)"/.exec(disposition);
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = match?.[1] ?? fallbackName;
  document.body.appendChild(a);
  a.click();
  a.remove();
  setTimeout(() => URL.revokeObjectURL(url), 10_000);
}

export function errorMessage(e: unknown): string {
  if (e instanceof ApiError) {
    return e.message;
  }
  if (e instanceof Error) {
    return e.message;
  }
  return String(e);
}
