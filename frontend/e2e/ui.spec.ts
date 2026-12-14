import { createHash } from 'node:crypto';
import { expect, test, type Page, type Route } from '@playwright/test';

/** Simulierte REST-API für reine Oberflächentests. */
async function mockApi(page: Page, handlers: Record<string, (route: Route) => unknown>) {
  await page.route('**/api/**', async (route) => {
    const req = route.request();
    const url = new URL(req.url());
    const key = `${req.method()} ${url.pathname}`;
    const handler = handlers[key] ?? Object.entries(handlers).find(([k]) => k.endsWith('*') && key.startsWith(k.slice(0, -1)))?.[1];
    if (handler) {
      return handler(route);
    }
    if (url.pathname === '/api/auth/session') {
      return route.fulfill({ json: { authenticated: false, roles: [], mfaVerified: false, adminMfaRequired: false } });
    }
    if (url.pathname === '/api/public/config') {
      return route.fulfill({
        json: { languages: ['de', 'en'], maintenance: false, maintenanceMessage: '', registrationOpen: true, powDifficulty: 0,
          footer: { de: 'FindMe – Verloren. Gefunden. Verbunden.', en: 'FindMe – Lost. Found. Connected.' }, privacyUrl: '/privacy', imprintUrl: '/imprint', baseUrl: '' },
        headers: { 'Set-Cookie': 'XSRF-TOKEN=test; Path=/' },
      });
    }
    if (url.pathname === '/api/public/challenge') {
      return route.fulfill({ json: { challenge: 'x', difficulty: 0 } });
    }
    return route.fulfill({ status: 404, json: { code: 'NOT_FOUND', detail: 'Nicht gefunden' } });
  });
}

const now = new Date().toISOString();
const page = {
  state: 'ACTIVE', itemType: 'FINDME', greeting: 'Danke fürs Melden!', defaultGreeting: 'Deine Identität bleibt geschützt.',
  itemName: 'Schlüsselbund', category: 'Schlüssel', hasPhoto: false, lostStatus: 'LOST', finderReward: '20 € Finderlohn', powDifficulty: 0, preview: false,
};
const conversation = (messages: unknown[]) => ({
  publicId: 'Pub123456789012345678', status: 'OPEN', itemType: 'FINDME', itemName: 'Schlüsselbund', createdAt: now, lastActivityAt: now,
  blockedByMe: false, blockedByOther: false, canWrite: true, messages, shares: [], finderEmailVerified: false, unread: 0,
});

test('Finder schreibt ohne Registrierung und erhält einen persönlichen Link', async ({ page: p }) => {
  let sent: Record<string, unknown> | null = null;
  await mockApi(p, {
    'GET /api/public/f/Tok12345678901234567890': (r) => r.fulfill({ json: page }),
    'POST /api/public/f/Tok12345678901234567890/contact': async (r) => {
      sent = r.request().postDataJSON();
      return r.fulfill({ status: 201, json: { conversationId: 'Pub123456789012345678', accessToken: 'secret', resumeLink: 'https://findme.example/c/Pub123456789012345678#secret' } });
    },
    'GET /api/public/conversations/Pub123456789012345678': (r) => r.fulfill({
      json: conversation([{ id: 1, sender: 'FINDER', body: 'Liegt im Büro.', attachmentIds: [], createdAt: now, own: true }]),
    }),
    'POST /api/public/conversations/Pub123456789012345678/read': (r) => r.fulfill({ status: 204 }),
  });

  await p.goto('/f/Tok12345678901234567890');
  await expect(p.getByRole('heading', { name: 'Vielen Dank, dass du mich gefunden hast!' })).toBeVisible();
  await expect(p.getByText('Als verloren gemeldet')).toBeVisible();
  await expect(p.getByText('20 € Finderlohn')).toBeVisible();
  await expect(p.getByRole('link', { name: 'HNP DataTech Consulting GmbH' })).toHaveAttribute('href', 'https://hnp-datatech.at');
  await p.getByLabel('Deine Nachricht').fill('Liegt im Büro.');
  await p.getByRole('button', { name: 'Nachricht senden' }).click();

  await expect(p.getByText('Deine Nachricht wurde gesendet!')).toBeVisible();
  await expect(p.getByLabel('Persönlicher Link')).toHaveValue('https://findme.example/c/Pub123456789012345678#secret');
  await expect(p.getByText('Liegt im Büro.').last()).toBeVisible();
  expect(sent).toMatchObject({ message: 'Liegt im Büro.', language: 'de', website: '' });
});

test('Persönlicher Link funktioniert auch nach „Kein Zugriff“ im selben Tab', async ({ page: p }) => {
  let withToken = false;
  await mockApi(p, {
    'GET /api/public/conversations/Pub123456789012345678': (r) => (withToken
      ? r.fulfill({ json: conversation([{ id: 1, sender: 'OWNER', body: 'Hallo Finder', attachmentIds: [], createdAt: now, own: false }]) })
      : r.fulfill({ status: 403, json: { code: 'FINDER_ACCESS_DENIED', detail: 'Kein Zugriff' } })),
    'POST /api/public/conversations/Pub123456789012345678/session': (r) => {
      withToken = true;
      return r.fulfill({ json: conversation([{ id: 1, sender: 'OWNER', body: 'Hallo Finder', attachmentIds: [], createdAt: now, own: false }]) });
    },
    'POST /api/public/conversations/Pub123456789012345678/read': (r) => r.fulfill({ status: 204 }),
  });
  await p.goto('/c/Pub123456789012345678');
  await expect(p.getByRole('heading', { name: 'Kein Zugriff auf diese Konversation.' })).toBeVisible();
  await p.goto('/c/Pub123456789012345678#geheim');
  await expect(p.getByText('Hallo Finder')).toBeVisible();
});

test('Unaktivierter Vorratscode führt zur Aktivierung', async ({ page: p }) => {
  await mockApi(p, {
    'GET /api/public/f/Stock5678901234567890ab': (r) => r.fulfill({ json: { state: 'UNASSIGNED', itemType: 'FINDME', hasPhoto: false, powDifficulty: 0, preview: false } }),
  });
  await p.goto('/f/Stock5678901234567890ab');
  await expect(p.getByText('Dieser Aufkleber ist noch nicht aktiviert.')).toBeVisible();
  await expect(p.getByRole('link', { name: 'Aufkleber aktivieren' })).toHaveAttribute('href', '/app/activate?token=Stock5678901234567890ab');
});

test('Ohne Token kein Zugriff auf eine bestehende Konversation', async ({ page: p }) => {
  await mockApi(p, {
    'GET /api/public/conversations/Pub123456789012345678': (r) => r.fulfill({ status: 403, json: { code: 'FINDER_ACCESS_DENIED', detail: 'Kein Zugriff' } }),
  });
  await p.goto('/c/Pub123456789012345678');
  await expect(p.getByRole('heading', { name: 'Kein Zugriff auf diese Konversation.' })).toBeVisible();
  await expect(p.getByRole('link', { name: 'Zugang wiederherstellen' })).toBeVisible();
});

test('Persönlicher Link wird gegen Cookie getauscht und aus der Adresse entfernt', async ({ page: p }) => {
  let token = '';
  await mockApi(p, {
    'POST /api/public/conversations/Pub123456789012345678/session': (r) => {
      token = r.request().postDataJSON().token;
      return r.fulfill({ json: conversation([{ id: 1, sender: 'OWNER', body: 'Danke!', attachmentIds: [], createdAt: now, own: false }]) });
    },
    'POST /api/public/conversations/Pub123456789012345678/read': (r) => r.fulfill({ status: 204 }),
  });
  await p.goto('/c/Pub123456789012345678#geheimesToken');
  await expect(p.getByText('Danke!')).toBeVisible();
  expect(token).toBe('geheimesToken');
  expect(new URL(p.url()).hash).toBe('');
});

test('Eigentümer meldet sich an und sieht seine Übersicht', async ({ page: p }) => {
  let loggedIn = false;
  const session = { authenticated: true, id: 1, email: 'demo@findme.example', roles: ['USER'], mfaVerified: false, adminMfaRequired: false, language: 'de' };
  await mockApi(p, {
    'GET /api/auth/session': (r) => r.fulfill({ json: loggedIn ? session : { authenticated: false, roles: [], mfaVerified: false, adminMfaRequired: false } }),
    'POST /api/auth/login': (r) => { loggedIn = true; return r.fulfill({ json: { mfaRequired: false, session } }); },
    'GET /api/items': (r) => r.fulfill({
      json: [{ id: 5, itemType: 'FINDME', categoryCode: 'KEYS', name: 'Schlüsselbund', lostStatus: 'LOST', active: true,
        visibility: { name: true, description: false, photo: false, category: true, reward: true, lostStatus: true }, hasPhoto: false,
        createdAt: now, updatedAt: now, qrCodes: [], unreadMessages: 2, openConversations: 1 }],
    }),
    'GET /api/conversations': (r) => r.fulfill({ json: [] }),
    'GET /api/notifications/unread-count': (r) => r.fulfill({ json: { count: 1 } }),
  });
  await p.goto('/login');
  await p.getByLabel('E-Mail-Adresse').fill('demo@findme.example');
  await p.getByLabel('Passwort').fill('FindMe-Demo-2026!');
  await p.getByRole('button', { name: 'Anmelden' }).click();
  await expect(p.getByRole('heading', { name: 'Meine Übersicht' })).toBeVisible();
  await expect(p.getByRole('link', { name: 'Schlüsselbund' })).toBeVisible();
});

test('Administration verlangt den zweiten Faktor', async ({ page: p }) => {
  let step = 0;
  const admin = { authenticated: true, id: 2, email: 'admin@findme.example', roles: ['USER', 'ADMIN'], mfaVerified: true, adminMfaRequired: false, language: 'de' };
  await mockApi(p, {
    'GET /api/auth/session': (r) => r.fulfill({ json: step === 2 ? admin : { authenticated: false, roles: [], mfaVerified: false, adminMfaRequired: false } }),
    'POST /api/auth/login': (r) => { step = 1; return r.fulfill({ json: { mfaRequired: true } }); },
    'POST /api/auth/login/2fa': (r) => { step = 2; return r.fulfill({ json: { mfaRequired: false, session: admin } }); },
    'GET /api/admin/statistics': (r) => r.fulfill({
      json: { users: 1248, activeUsers: 1200, blockedUsers: 3, items: 4732, lostItems: 12, qrCodes: 5000, unassignedStockCodes: 300, qrScans: 8521,
        qrScansLast30Days: 900, successfulReturns: 317, openConversations: 186, openReports: 4,
        usersPerMonth: [{ month: '2026-10', count: 100 }, { month: '2026-11', count: 120 }], conversationsPerMonth: [] },
    }),
  });
  await p.goto('/admin/');
  await p.getByLabel('E-Mail-Adresse').fill('admin@findme.example');
  await p.getByLabel('Passwort').fill('x');
  await p.getByRole('button', { name: 'Anmelden' }).click();
  await expect(p.getByRole('heading', { name: 'Zwei-Faktor-Bestätigung' })).toBeVisible();
  await p.getByLabel('Code').fill('123456');
  await p.getByRole('button', { name: 'Bestätigen' }).click();
  await expect(p.getByRole('heading', { name: 'FindMe & ContactMe Administration' })).toBeVisible();
  await expect(p.getByRole('img', { name: 'HNP DataTech Consulting GmbH' })).toBeVisible();
  await expect(p.getByText(/^1[.\u202f\u00a0 ]?248$/)).toBeVisible();
  await expect(p.getByText('Offene Missbrauchsmeldungen')).toBeVisible();
});

test('Administration: E-Mail-Versand testen', async ({ page: p }) => {
  const admin = { authenticated: true, id: 2, email: 'admin@findme.example', roles: ['USER', 'ADMIN'], mfaVerified: true, adminMfaRequired: false, language: 'de' };
  let requested = '';
  await mockApi(p, {
    'GET /api/auth/session': (r) => r.fulfill({ json: admin }),
    'GET /api/admin/email-templates': (r) => r.fulfill({ json: [{ code: 'VERIFY_EMAIL', language: 'de', subject: 'Bitte bestätigen', body: 'Hallo' }] }),
    'POST /api/admin/test-mail': (r) => {
      requested = (r.request().postDataJSON() as { to: string }).to;
      return r.fulfill({ json: { sent: false, server: 'smtp.example.at:587', error: '535 Authentication failed' } });
    },
  });
  await p.goto('/admin/templates');
  await p.getByLabel('Empfänger').fill('office@hnp-datatech.at');
  await p.getByRole('button', { name: 'Test-E-Mail senden' }).click();
  await expect(p.getByText(/fehlgeschlagen: 535 Authentication failed/)).toBeVisible();
  expect(requested).toBe('office@hnp-datatech.at');
});

test('Finder kann auch ohne HTTPS schreiben (kein WebCrypto, Aufruf über http://IP)', async ({ page: p }) => {
  // Browser stellen crypto.subtle nur in sicheren Kontexten bereit – hier nachgestellt
  await p.addInitScript(() => Object.defineProperty(window.crypto, 'subtle', { value: undefined, configurable: true }));
  let sent: Record<string, unknown> | null = null;
  await mockApi(p, {
    'GET /api/public/challenge': (r) => r.fulfill({ json: { challenge: '1800000600.10.abc.sig', difficulty: 10 } }),
    'GET /api/public/f/Tok12345678901234567890': (r) => r.fulfill({ json: { ...page, powDifficulty: 10 } }),
    'POST /api/public/f/Tok12345678901234567890/contact': async (r) => {
      sent = r.request().postDataJSON();
      return r.fulfill({ status: 201, json: { conversationId: 'Pub123456789012345678', accessToken: 'secret', resumeLink: 'http://203.0.113.7:8088/c/Pub123456789012345678#secret' } });
    },
    'GET /api/public/conversations/Pub123456789012345678': (r) => r.fulfill({
      json: conversation([{ id: 1, sender: 'FINDER', body: 'Hallo, hab\'s gefunden.', attachmentIds: [], createdAt: now, own: true }]),
    }),
    'POST /api/public/conversations/Pub123456789012345678/read': (r) => r.fulfill({ status: 204 }),
  });

  await p.goto('/f/Tok12345678901234567890');
  expect(await p.evaluate(() => typeof window.crypto.subtle)).toBe('undefined');
  await p.getByLabel('Deine Nachricht').fill('Hallo, hab\'s gefunden.');
  await p.getByRole('button', { name: 'Nachricht senden' }).click();
  await expect(p.getByText('Deine Nachricht wurde gesendet!')).toBeVisible();
  await expect(p.getByText(/digest/)).toHaveCount(0);
  expect(sent).toMatchObject({ powChallenge: '1800000600.10.abc.sig' });

  // Nonce muss die Aufgabe tatsächlich lösen (Prüfung mit Node-Crypto)
  const nonce = String((sent as unknown as Record<string, unknown>).powNonce);
  const digest = createHash('sha256').update(`1800000600.10.abc.sig:${nonce}`).digest();
  expect(digest[0]).toBe(0);
  expect(digest[1] & 0xc0).toBe(0);
});
