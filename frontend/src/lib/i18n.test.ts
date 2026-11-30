import { describe, expect, it } from 'vitest';
import { dictionaries, translate } from './i18n';

describe('Mehrsprachigkeit', () => {
  it('ersetzt Platzhalter', () => {
    expect(translate('de', 'settings.2faOn', { n: 7 })).toBe('Aktiv – 7 Wiederherstellungscodes übrig.');
    expect(translate('en', 'settings.2faOn', { n: 7 })).toBe('Active – 7 recovery codes left.');
  });

  it('fällt auf Deutsch und dann auf den Schlüssel zurück', () => {
    expect(translate('en', 'app.name')).toBe('FindMe & ContactMe');
    expect(translate('en', 'gibt.es.nicht')).toBe('gibt.es.nicht');
  });

  it('englische Übersetzung ist vollständig (bis auf sprachneutrale Begriffe)', () => {
    const neutral = new Set(['app.name', 'app.claim2', 'type.FINDME', 'type.CONTACTME']);
    const missing = Object.keys(dictionaries.de).filter((k) => !(k in dictionaries.en) && !neutral.has(k));
    expect(missing).toEqual([]);
    const orphans = Object.keys(dictionaries.en).filter((k) => !(k in dictionaries.de));
    expect(orphans).toEqual([]);
  });
});
