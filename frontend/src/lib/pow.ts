/** Bot-Schutz: löst die Proof-of-Work-Aufgabe des Servers im Browser (ohne Drittanbieter). */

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

export async function solvePow(challenge: string, difficulty: number, signal?: AbortSignal): Promise<string> {
  if (difficulty <= 0) {
    return '0';
  }
  const enc = new TextEncoder();
  for (let n = 0; n < 50_000_000; n++) {
    if (signal?.aborted) {
      throw new DOMException('abgebrochen', 'AbortError');
    }
    const digest = await crypto.subtle.digest('SHA-256', enc.encode(`${challenge}:${n}`));
    if (leadingZeroBits(new Uint8Array(digest)) >= difficulty) {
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
