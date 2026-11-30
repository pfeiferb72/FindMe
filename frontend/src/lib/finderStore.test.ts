import { beforeEach, describe, expect, it } from 'vitest';
import { forgetConversation, loadConversations, rememberConversation } from './finderStore';

describe('Finder-Konversationen auf dem Gerät', () => {
  beforeEach(() => window.localStorage.clear());

  it('merkt sich Konversationen ohne Zugangstoken', () => {
    rememberConversation({ publicId: 'abc', qrToken: 'q1', itemName: 'Schlüssel', createdAt: '2026-11-27T08:00:00Z' });
    rememberConversation({ publicId: 'def', createdAt: '2026-11-27T09:00:00Z' });
    rememberConversation({ publicId: 'abc', qrToken: 'q1', createdAt: '2026-11-27T10:00:00Z' });
    const list = loadConversations();
    expect(list.map((c) => c.publicId)).toEqual(['abc', 'def']);
    expect(JSON.stringify(list)).not.toMatch(/token":"(?!q1)/);
    forgetConversation('abc');
    expect(loadConversations().map((c) => c.publicId)).toEqual(['def']);
  });

  it('ignoriert beschädigte Daten', () => {
    window.localStorage.setItem('findme.finder.conversations', '{kaputt');
    expect(loadConversations()).toEqual([]);
  });
});
