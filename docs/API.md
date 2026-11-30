# REST-API

Die vollständige, maschinenlesbare Beschreibung liefert das Backend als OpenAPI 3:

- JSON: `GET /api/docs`
- Oberfläche: `GET /api/docs/ui`

## Konventionen

- JSON, UTF-8; Zeitstempel ISO-8601 (UTC).
- Fehler als RFC 7807 *Problem Details* mit maschinenlesbarem `code`, z. B.
  `{"status":409,"code":"ITEM_LIMIT_REACHED","detail":"Du hast das Limit von 5 Gegenständen erreicht"}`;
  Validierungsfehler zusätzlich mit `fields`.
- Authentifizierung über Sitzungs-Cookie `FINDME_SESSION` (nach `POST /api/auth/login`).
- **CSRF:** Jede Antwort setzt das Cookie `XSRF-TOKEN`; schreibende Aufrufe senden es im Header `X-XSRF-TOKEN`.
- Finder authentifizieren sich je Konversation über das HttpOnly-Cookie `FMF_<id>` oder den Header
  `X-Finder-Token`.
- Rate Limiting: Antwort `429` mit `Retry-After`.
- Wartungsmodus: schreibende Aufrufe außerhalb der Administration erhalten `503` (`code: MAINTENANCE`).

## Kernschnittstellen (Kap. 10)

| Methode | Endpunkt | Funktion |
|---|---|---|
| POST | `/api/auth/register` | Registrierung (Antwort immer 202, keine Konten-Enumeration) |
| POST | `/api/auth/verify-email` | E-Mail bestätigen |
| POST | `/api/auth/login` | Anmeldung, ggf. `mfaRequired: true` |
| POST | `/api/auth/login/2fa` | Zweiter Faktor (TOTP oder Wiederherstellungscode) |
| POST | `/api/auth/logout` | Abmelden |
| GET | `/api/auth/session` | Sitzungsinformation |
| POST | `/api/auth/password/forgot`, `/password/reset` | Passwort zurücksetzen |
| GET/PATCH | `/api/users/me` | Profil, Benachrichtigungen |
| POST | `/api/users/me/password`, `/email` | Passwort bzw. Anmelde-E-Mail ändern |
| POST | `/api/users/me/2fa/setup`, `/enable`, `/disable` | Zwei-Faktor-Authentifizierung |
| GET | `/api/users/me/export` | Datenexport (JSON) |
| DELETE | `/api/users/me` | Konto löschen |
| GET | `/api/users/me/stats` | Eigene Statistik |
| GET/POST | `/api/items` | Eigene Gegenstände / anlegen (erzeugt automatisch einen QR-Code) |
| GET/PATCH/DELETE | `/api/items/{id}` | Gegenstand |
| POST | `/api/items/{id}/status` | Verluststatus `NORMAL`/`LOST`/`RETURNED` |
| POST/GET/DELETE | `/api/items/{id}/photo` | Foto |
| GET | `/api/items/{id}/preview` | Vorschau der öffentlichen Seite |
| GET/POST | `/api/items/{id}/qr` | QR-Codes des Gegenstands / weiteren erzeugen |
| GET/PATCH | `/api/qr/{id}` | QR-Code, Beschriftung |
| GET | `/api/qr/{id}/png?size=`, `/svg`, `/pdf?size=SMALL\|MEDIUM\|LARGE&label=` | Downloads |
| POST | `/api/qr/sheet` | A4-Bogen mit mehreren Codes |
| POST | `/api/qr/{id}/deactivate`, `/reactivate`, `/replace` | Deaktivieren, Reaktivieren, Ersatzcode |
| GET | `/api/qr/{id}/stats?days=30` | Aufrufstatistik |
| POST | `/api/qr/activate` | Vorratscode mit Aktivierungsschlüssel zuordnen |
| GET | `/api/public/f/{token}` | Öffentliche Finder-Seite (zählt den Aufruf) |
| GET | `/api/public/f/{token}/photo` | Freigegebenes Foto |
| GET | `/api/public/challenge` | Bot-Schutz-Aufgabe |
| POST | `/api/public/f/{token}/contact` | Konversation beginnen (liefert Zugangstoken und persönlichen Link) |
| GET/POST/DELETE | `/api/public/conversations/{id}[/session\|/messages\|/attachments\|/share\|/close\|/block\|/email\|/report\|/read]` | Konversation aus Sicht des Finders |
| POST | `/api/public/finder-recover` | Zugang per bestätigter E-Mail wiederherstellen |
| POST | `/api/public/finder-email/verify` | Finder-E-Mail bestätigen |
| POST | `/api/public/reports` | Missbrauch ohne Konto melden |
| GET | `/api/conversations` | Eigene Konversationen |
| GET | `/api/conversations/{id}` | Konversation inkl. Nachrichten und Freigaben |
| GET/POST | `/api/conversations/{id}/messages` | Nachrichten abrufen (`?after=<id>`) / senden |
| POST/GET | `/api/conversations/{id}/attachments[/{attId}]` | Bild senden / abrufen |
| POST/DELETE | `/api/conversations/{id}/share[/{shareId}]` | Kontaktdaten freigeben / zurückziehen |
| POST | `/api/conversations/{id}/close`, `/block`, `/read`, `/report` | Beenden, Blockieren, gelesen, Melden |
| POST | `/api/reports` | Missbrauch melden (angemeldet) |
| GET/POST | `/api/notifications[/{id}/read\|/read-all\|/unread-count]` | Interne Benachrichtigungen |
| GET | `/api/categories`, `/api/plans`, `/api/public/config`, `/api/public/texts/{key}` | Öffentliche Stammdaten |

## Administration (Rolle ADMIN mit 2FA)

| Methode | Endpunkt | Funktion |
|---|---|---|
| GET | `/api/admin/users?q=&status=&role=&page=` | Benutzerübersicht, Suche, Filter |
| GET | `/api/admin/users/{id}` | Detail (Zugriff wird protokolliert) |
| POST | `/api/admin/users/{id}/status` | `ACTIVATE`, `DEACTIVATE`, `BLOCK` |
| PUT | `/api/admin/users/{id}/roles` | Rollen |
| PATCH | `/api/admin/users/{id}/limits` | Individuelles Limit, Tarif |
| POST | `/api/admin/users/{id}/export`, `/delete`, `/sessions/revoke` | Datenschutzanfragen, Löschung, Sitzungen |
| GET | `/api/admin/items`, `/api/admin/qr?q=` | Gegenstände, QR-Prüfung |
| POST | `/api/admin/qr/{id}/deactivate`, `/reactivate` | QR-Codes sperren |
| GET/POST | `/api/admin/qr-stock` | Vorratscodes (POST liefert ZIP mit Aufkleber-PDF und Aktivierungsschlüsseln) |
| POST | `/api/admin/qr-stock/{batchId}/deactivate` | Freie Codes einer Charge sperren |
| GET/POST/PATCH | `/api/admin/categories`, `/api/admin/plans` | Kategorien, Tarife |
| GET | `/api/admin/statistics` | Systemstatistik |
| GET/PATCH | `/api/admin/settings` | Systemkonfiguration |
| GET/PUT | `/api/admin/email-templates[/{code}/{lang}]` | E-Mail-Vorlagen |
| GET | `/api/admin/audit-logs`, `/api/admin/security-events` | Protokolle |
| POST | `/api/admin/system-message`, `/api/admin/retention/run` | Systemnachricht, Aufbewahrungslauf |

## Moderation (Rolle ADMIN oder MODERATOR mit 2FA)

| Methode | Endpunkt | Funktion |
|---|---|---|
| GET | `/api/admin/moderation/reports?status=` | Meldungen |
| GET/PATCH | `/api/admin/moderation/reports/{id}` | Detail inkl. Zugriffsprotokoll, Bearbeitung |
| POST | `/api/admin/moderation/reports/{id}/access` | Zweckgebundener, protokollierter Zugriff auf die gemeldete Konversation (Begründung Pflicht) |
| POST | `/api/admin/moderation/reports/{id}/actions` | `DEACTIVATE_QR`, `CLOSE_CONVERSATION`, `BLOCK_OWNER` (nur ADMIN) |
