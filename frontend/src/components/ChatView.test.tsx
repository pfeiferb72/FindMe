import { cleanup, render, screen } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { ConversationView, Message } from '../api/types';
import { I18nProvider } from '../lib/i18n';
import { ChatView, senderLabel } from './ChatView';

const msg = (over: Partial<Message>): Message => ({ id: 1, sender: 'FINDER', body: 'Hallo', attachmentIds: [], createdAt: new Date().toISOString(), own: false, ...over });

const view = (over: Partial<ConversationView> = {}): ConversationView => ({
  publicId: 'abc', status: 'OPEN', itemType: 'FINDME', createdAt: new Date().toISOString(), lastActivityAt: new Date().toISOString(),
  blockedByMe: false, blockedByOther: false, canWrite: true, shares: [], finderEmailVerified: false, unread: 0,
  messages: [
    msg({ id: 1, sender: 'FINDER', body: 'Ich habe deinen Schlüsselbund gefunden.' }),
    msg({ id: 2, sender: 'OWNER', body: 'Vielen Dank!', own: true }),
    msg({ id: 3, sender: 'SYSTEM', body: 'Der Eigentümer hat Kontaktdaten freigegeben.' }),
  ],
  ...over,
});

describe('ChatView', () => {
  beforeEach(() => {
    vi.stubGlobal('fetch', vi.fn(async () => new Response(null, { status: 204 })));
  });
  afterEach(() => { cleanup(); vi.unstubAllGlobals(); });

  it('benennt Absender aus Sicht des Betrachters', () => {
    const t = (k: string) => k;
    expect(senderLabel(msg({ sender: 'OWNER' }), 'OWNER', t)).toBe('chat.you');
    expect(senderLabel(msg({ sender: 'FINDER' }), 'OWNER', t)).toBe('chat.finder');
    expect(senderLabel(msg({ sender: 'SYSTEM' }), 'FINDER', t)).toBe('chat.system');
  });

  it('zeigt Verlauf, eigene Nachrichten rechts und Systemhinweise', () => {
    const { container } = render(<I18nProvider initial="de"><ChatView base="/api/conversations/1" viewer="OWNER" initial={view()} reload={() => undefined} /></I18nProvider>);
    expect(screen.getByText('Ich habe deinen Schlüsselbund gefunden.')).toBeTruthy();
    expect(container.querySelectorAll('.bubble-row.own')).toHaveLength(1);
    expect(container.querySelectorAll('.bubble-row.system')).toHaveLength(1);
    expect(screen.getByPlaceholderText('Nachricht schreiben …')).toBeTruthy();
  });

  it('sperrt die Eingabe bei beendeten Konversationen', () => {
    render(<I18nProvider initial="de"><ChatView base="/x" viewer="FINDER" initial={view({ status: 'CLOSED', canWrite: false })} reload={() => undefined} /></I18nProvider>);
    expect(screen.queryByPlaceholderText('Nachricht schreiben …')).toBeNull();
    expect(screen.getByText('Diese Konversation wurde beendet.')).toBeTruthy();
  });

  it('zeigt freigegebene Kontaktdaten', () => {
    render(<I18nProvider initial="de"><ChatView base="/x" viewer="FINDER" reload={() => undefined}
      initial={view({ shares: [{ id: 9, party: 'OWNER', phone: '+43 660 1234567', createdAt: new Date().toISOString(), own: false }] })} /></I18nProvider>);
    expect(screen.getByText('Vom Eigentümer freigegeben')).toBeTruthy();
    expect(screen.getByText('+43 660 1234567')).toBeTruthy();
  });
});
