/** Bot-Schutz: löst die Proof-of-Work-Aufgabe des Servers im Browser (ohne Drittanbieter). */
import { sha256 } from './sha256';

export function leadingZeroBits(hash: Uint8Array): number {
  let bits = 0;
  for (const byte of hash) {
    if (byte === 0) {
      bits += 8;
      continue;
    }
    bits += Math.clz32(byte) - 24;
    break;
  }
  return bits;
}

/** WebCrypto gibt es nur in sicheren Kontexten (HTTPS, localhost); sonst eigene Implementierung. */
function webCryptoAvailable(): boolean {
  return typeof crypto !== 'undefined' && typeof crypto.subtle?.digest === 'function';
}

export async function solvePow(challenge: string, difficulty: number, signal?: AbortSignal, useWebCrypto = webCryptoAvailable()): Promise<string> {
  if (difficulty <= 0) {
    return '0';
  }
  const enc = new TextEncoder();
  for (let n = 0; n < 50_000_000; n++) {
    if (signal?.aborted) {
      throw new DOMException('abgebrochen', 'AbortError');
    }
    const input = enc.encode(`${challenge}:${n}`);
    let digest: Uint8Array;
    if (useWebCrypto) {
      digest = new Uint8Array(await crypto.subtle.digest('SHA-256', input));
    } else {
      digest = sha256(input);
      // Oberfläche zwischendurch reagieren lassen
      if (n % 2000 === 1999) {
        await new Promise((resolve) => setTimeout(resolve, 0));
      }
    }
    if (leadingZeroBits(digest) >= difficulty) {
      return String(n);
    }
  }
  throw new Error('Sicherheitsprüfung konnte nicht gelöst werden');
}

export interface PowSolution {
  powChallenge: string;
  powNonce: string;
}

/** Holt eine Aufgabe vom Server und löst sie. */
export async function fetchAndSolve(signal?: AbortSignal): Promise<PowSolution> {
  const res = await fetch('/api/public/challenge', { credentials: 'same-origin', signal });
  const data = (await res.json()) as { challenge: string; difficulty: number };
  const nonce = await solvePow(data.challenge, data.difficulty, signal);
  return { powChallenge: data.challenge, powNonce: nonce };
}
