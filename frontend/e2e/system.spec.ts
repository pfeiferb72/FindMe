import { expect, test } from '@playwright/test';

/**
 * Ende-zu-Ende im Browser gegen das vollständige System (docker compose, Profil „demo“).
 * Läuft nur, wenn E2E_BASE_URL gesetzt ist (CI-Job „Docker Compose“).
 */
test.skip(!process.env.E2E_BASE_URL, 'nur gegen laufendes Gesamtsystem');

test('Finder-Nachricht kommt beim Eigentümer an', async ({ browser }) => {
  // Eigentümer meldet sich an und ermittelt die Finder-URL seines Fahrrads
  const ownerCtx = await browser.newContext();
  const owner = await ownerCtx.newPage();
  await owner.goto('/login');
  await owner.getByLabel('E-Mail-Adresse').fill('demo@findme.example');
  await owner.getByLabel('Passwort').fill('FindMe-Demo-2026!');
  await owner.getByRole('button', { name: 'Anmelden' }).click();
  await expect(owner.getByRole('heading', { name: 'Meine Übersicht' })).toBeVisible();
  const items = await owner.evaluate(async () => (await fetch('/api/items')).json());
  const bike = items.find((i: { name: string }) => i.name === 'Fahrrad');
  const finderPath = new URL(bike.qrCodes[0].url).pathname;

  // Finder in einem getrennten Browserkontext (kein gemeinsamer Cookie-Speicher)
  const finderCtx = await browser.newContext();
  const finder = await finderCtx.newPage();
  await finder.goto(finderPath);
  await expect(finder.getByRole('heading', { name: 'Vielen Dank, dass du mich gefunden hast!' })).toBeVisible();
  const text = `Browser-E2E ${Date.now()}: Dein Fahrrad steht beim Bahnhof.`;
  const reply = `Danke, ich hole es ab! (${Date.now()})`;
  await finder.getByLabel('Deine Nachricht').fill(text);
  await finder.getByRole('button', { name: 'Nachricht senden' }).click();
  await expect(finder.getByText('Deine Nachricht wurde gesendet!')).toBeVisible({ timeout: 20_000 });
  const resumeLink = await finder.getByLabel('Persönlicher Link').inputValue();
  expect(resumeLink).toMatch(/\/c\/[0-9A-Za-z]{22}#[0-9A-Za-z]{43}$/);

  // Eigentümer sieht die Nachricht und antwortet
  await owner.goto('/app/conversations');
  await owner.getByRole('link', { name: 'Fahrrad' }).first().click();
  await expect(owner.locator('.bubble', { hasText: text })).toBeVisible();
  await owner.getByLabel('Nachricht schreiben …').fill(reply);
  await owner.getByRole('button', { name: 'Senden', exact: true }).click();
  await expect(owner.locator('.bubble', { hasText: reply })).toBeVisible();

  // Dritter Browser ohne Link: kein Zugriff; mit persönlichem Link: Antwort sichtbar
  const otherCtx = await browser.newContext();
  const other = await otherCtx.newPage();
  const conversationPath = new URL(resumeLink).pathname;
  await other.goto(conversationPath);
  await expect(other.getByRole('heading', { name: 'Kein Zugriff auf diese Konversation.' })).toBeVisible();
  await other.goto(conversationPath + new URL(resumeLink).hash);
  await expect(other.locator('.bubble', { hasText: reply })).toBeVisible();
});
