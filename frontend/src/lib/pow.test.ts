import { describe, expect, it } from 'vitest';
import { leadingZeroBits, solvePow } from './pow';
import { sha256 } from './sha256';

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

  it('SHA-256 ohne WebCrypto entspricht WebCrypto', async () => {
    const enc = new TextEncoder();
    const hex = (b: Uint8Array) => Array.from(b, (x) => x.toString(16).padStart(2, '0')).join('');
    expect(hex(sha256(enc.encode('abc')))).toBe('ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad');
    expect(hex(sha256(new Uint8Array(0)))).toBe('e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855');
    for (const text of ['x', 'a'.repeat(55), 'b'.repeat(56), 'c'.repeat(64), 'ä€😀'.repeat(40)]) {
      const expected = new Uint8Array(await crypto.subtle.digest('SHA-256', enc.encode(text)));
      expect(hex(sha256(enc.encode(text)))).toBe(hex(expected));
    }
  });

  it('löst Aufgaben auch ohne WebCrypto (Aufruf über http://IP)', async () => {
    const challenge = '1800000600.10.def.sig';
    const nonce = await solvePow(challenge, 10, undefined, false);
    const digest = new Uint8Array(await crypto.subtle.digest('SHA-256', new TextEncoder().encode(`${challenge}:${nonce}`)));
    expect(leadingZeroBits(digest)).toBeGreaterThanOrEqual(10);
  });

  it('liefert bei Schwierigkeit 0 sofort', async () => {
    expect(await solvePow('x', 0)).toBe('0');
  });
});
