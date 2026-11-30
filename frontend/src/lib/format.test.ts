import { describe, expect, it } from 'vitest';
import { formatChatTime, osmLink, toIso } from './format';

describe('Formatierung', () => {
  it('kennzeichnet heutige Nachrichten mit „Heute“', () => {
    const now = new Date('2026-11-27T10:00:00');
    expect(formatChatTime(new Date('2026-11-27T08:30:00').toISOString(), 'de', now)).toMatch(/^Heute, 08:30$/);
    expect(formatChatTime(new Date('2026-11-27T08:30:00').toISOString(), 'en', now)).toMatch(/^Today, 08:30$/);
    expect(formatChatTime(new Date('2026-11-20T08:30:00').toISOString(), 'de', now)).not.toMatch(/^Heute/);
  });

  it('erzeugt einen OpenStreetMap-Link ohne eingebettete Kartenkacheln', () => {
    expect(osmLink(47.2692, 11.4041)).toBe('https://www.openstreetmap.org/?mlat=47.269200&mlon=11.404100#map=17/47.269200/11.404100');
  });

  it('wandelt JDBC-Zeitstempel um', () => {
    expect(toIso(0)).toBe('1970-01-01T00:00:00.000Z');
    expect(toIso(null)).toBeUndefined();
  });
});
