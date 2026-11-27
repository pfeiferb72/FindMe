/**
 * Liste der auf diesem Gerät begonnenen Konversationen. Gespeichert werden nur Kennung und
 * Anzeigename – das geheime Zugangstoken liegt ausschließlich im HttpOnly-Cookie.
 */
export interface StoredConversation {
  publicId: string;
  qrToken?: string;
  itemName?: string;
  itemType?: string;
  createdAt: string;
}

const KEY = 'findme.finder.conversations';

export function loadConversations(storage: Storage | undefined = safeStorage()): StoredConversation[] {
  if (!storage) {
    return [];
  }
  try {
    const raw = storage.getItem(KEY);
    const list = raw ? (JSON.parse(raw) as StoredConversation[]) : [];
    return Array.isArray(list) ? list.filter((c) => typeof c.publicId === 'string') : [];
  } catch {
    return [];
  }
}

export function rememberConversation(entry: StoredConversation, storage: Storage | undefined = safeStorage()): void {
  if (!storage) {
    return;
  }
  const list = loadConversations(storage).filter((c) => c.publicId !== entry.publicId);
  list.unshift(entry);
  try {
    storage.setItem(KEY, JSON.stringify(list.slice(0, 50)));
  } catch {
    // Speicher voll oder deaktiviert
  }
}

export function forgetConversation(publicId: string, storage: Storage | undefined = safeStorage()): void {
  if (!storage) {
    return;
  }
  try {
    storage.setItem(KEY, JSON.stringify(loadConversations(storage).filter((c) => c.publicId !== publicId)));
  } catch {
    // ignorieren
  }
}

function safeStorage(): Storage | undefined {
  try {
    return typeof window === 'undefined' ? undefined : window.localStorage;
  } catch {
    return undefined;
  }
}
