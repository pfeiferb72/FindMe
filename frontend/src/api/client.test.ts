import { describe, expect, it } from 'vitest';
import { ApiError, parseError, readCookie } from './client';

describe('API-Client', () => {
  it('liest Cookies', () => {
    expect(readCookie('XSRF-TOKEN', 'a=1; XSRF-TOKEN=abc%3D; b=2')).toBe('abc=');
    expect(readCookie('missing', 'a=1')).toBeNull();
  });

  it('übersetzt ProblemDetail in ApiError', async () => {
    const res = new Response(JSON.stringify({ code: 'ITEM_LIMIT_REACHED', detail: 'Limit erreicht', fields: { name: 'zu lang' } }), {
      status: 409,
      headers: { 'Content-Type': 'application/problem+json' },
    });
    const err = await parseError(res);
    expect(err).toBeInstanceOf(ApiError);
    expect(err.status).toBe(409);
    expect(err.code).toBe('ITEM_LIMIT_REACHED');
    expect(err.message).toBe('Limit erreicht');
    expect(err.fields.name).toBe('zu lang');
  });

  it('kommt mit Antworten ohne JSON zurecht', async () => {
    const err = await parseError(new Response('Bad Gateway', { status: 502, statusText: 'Bad Gateway' }));
    expect(err.code).toBe('HTTP_502');
  });
});
