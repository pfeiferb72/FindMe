import { describe, expect, it } from 'vitest';
import { leadingZeroBits, solvePow } from './pow';

describe('Proof-of-Work', () => {
  it('zählt führende Null-Bits', () => {
    expect(leadingZeroBits(new Uint8Array([0, 0x80]))).toBe(8);
    expect(leadingZeroBits(new Uint8Array([0, 0x0f]))).toBe(12);
    expect(leadingZeroBits(new Uint8Array([0xff]))).toBe(0);
  });

  it('löst eine Aufgabe, die der Server akzeptiert', async () => {
    const challenge = '1800000600.8.abc.sig';
    const nonce = await solvePow(challenge, 8);
    const digest = new Uint8Array(await crypto.subtle.digest('SHA-256', new TextEncoder().encode(`${challenge}:${nonce}`)));
    expect(leadingZeroBits(digest)).toBeGreaterThanOrEqual(8);
  });

  it('liefert bei Schwierigkeit 0 sofort', async () => {
    expect(await solvePow('x', 0)).toBe('0');
  });
});
