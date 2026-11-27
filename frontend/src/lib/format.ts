export function formatDateTime(iso: string | undefined, lang: string): string {
  if (!iso) {
    return '';
  }
  const d = new Date(iso);
  return d.toLocaleString(lang === 'en' ? 'en-GB' : 'de-AT', { dateStyle: 'medium', timeStyle: 'short' });
}

export function formatDate(iso: string | undefined, lang: string): string {
  if (!iso) {
    return '';
  }
  return new Date(iso).toLocaleDateString(lang === 'en' ? 'en-GB' : 'de-AT', { dateStyle: 'medium' });
}

/** „Heute, 08:30“ bzw. Datum – für Chatverläufe. */
export function formatChatTime(iso: string, lang: string, now: Date = new Date()): string {
  const d = new Date(iso);
  const time = d.toLocaleTimeString(lang === 'en' ? 'en-GB' : 'de-AT', { hour: '2-digit', minute: '2-digit' });
  const sameDay = d.getFullYear() === now.getFullYear() && d.getMonth() === now.getMonth() && d.getDate() === now.getDate();
  if (sameDay) {
    return (lang === 'en' ? 'Today, ' : 'Heute, ') + time;
  }
  return formatDate(iso, lang) + ', ' + time;
}

export function formatPrice(cents: number, currency: string, lang: string): string {
  return new Intl.NumberFormat(lang === 'en' ? 'en-GB' : 'de-AT', { style: 'currency', currency }).format(cents / 100);
}

export function osmLink(lat: number, lng: number): string {
  return `https://www.openstreetmap.org/?mlat=${lat.toFixed(6)}&mlon=${lng.toFixed(6)}#map=17/${lat.toFixed(6)}/${lng.toFixed(6)}`;
}

/** Zeitstempel aus JDBC-Zeilen (ISO-String oder Epoch-Millis) als ISO-String. */
export function toIso(value: unknown): string | undefined {
  if (value === null || value === undefined) {
    return undefined;
  }
  if (typeof value === 'number') {
    return new Date(value).toISOString();
  }
  return String(value);
}
