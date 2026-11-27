# Abnahmekriterien und Testabdeckung

## Testarten

| Art | Ort | Inhalt |
|---|---|---|
| Unit-Tests Backend | `backend/src/test/java/at/findme/{common,qr,storage}` | Token-Entropie, Base32/TOTP (RFC-6238-Vektoren), AES-GCM, Proof-of-Work, Rate Limiter, Bildbereinigung (EXIF-Entfernung, Typprüfung), A4-Layout |
| Integrationstests | `backend/src/test/java/at/findme/it/FindMeFlowIT.java` | Vollständiger API-Ablauf gegen PostgreSQL (MockMvc, Flyway, JPA-Validierung) |
| Unit-/Komponententests Frontend | `frontend/src/**/*.test.ts(x)` | PoW-Lösung, Übersetzungsvollständigkeit, API-Fehlerbehandlung, Gerätespeicher ohne Token, Chat-Darstellung |
| End-to-End | `deploy/smoke-test.sh` (CI-Job „Docker Compose“) | Gesamtsystem hinter Nginx: Finder-Ablauf mit Bot-Schutz, Cookie-Wiederaufruf, Fremdzugriff, Antwort, Foto im Object Storage, PDF, 2FA-Admin, OpenAPI, Backup-Integrität |
| Sicherheitstests | IT + Rauchtest | CSRF-Pflicht, Brute-Force-Sperre, fremde IDs, Admin ohne 2FA, Aktivierung ohne Schlüssel, Token-Widerruf |

Ausführung: `mvn verify`, `npm test`, `bash deploy/smoke-test.sh` – automatisiert in `.github/workflows/ci.yml`.

## Abdeckung der Testfälle (Kap. 15)

| ID | Testfall | Nachweis |
|---|---|---|
| T01 | Benutzer registrieren | IT `registerAndLogin` (Registrierung, Anmeldung vor Bestätigung abgelehnt, Bestätigung, Anmeldung) |
| T02 | Gegenstand registrieren | IT `completeFinderAndOwnerFlow`, Rauchtest |
| T03 | QR-Code generieren | IT (22 Zeichen, URL), Unit `CryptoTest` (Eindeutigkeit, 128 Bit) |
| T04 | QR-Code ausdrucken | IT (PDF, PNG, SVG, A4-Bogen), Rauchtest (`%PDF`), Unit `LabelLayoutTest` |
| T05 | QR-Code scannen | IT, Rauchtest |
| T06 | Nachricht ohne Registrierung | IT, Rauchtest (inkl. Proof-of-Work) |
| T07 | Benachrichtigung zustellen | IT (E-Mail-Versand `NEW_CONVERSATION`, interne Benachrichtigung) |
| T08 | Nachricht beantworten | IT, Rauchtest |
| T09 | Browser schließen und wieder öffnen | IT (persönlicher Link → Sitzung, HttpOnly-Cookie), Rauchtest (Cookie) |
| T10 | Fremder scannt denselben QR-Code | IT, Rauchtest (403 ohne Token, keine Konversationsdaten auf der Finder-Seite) |
| T11 | Kontaktdaten freigeben | IT (Bestätigung erforderlich, nur ausgewählte Felder sichtbar) |
| T12 | Gegenstand als zurückerhalten markieren | IT |
| T13 | QR-Code deaktivieren | IT (Seite INACTIVE, Kontakt 410) |
| T14 | Missbrauch melden | IT (Meldung in `abuse_reports`), Adminportal |
| T15 | Benutzer sperren | `AccountService.block` (Sitzungen, Codes, Konversationen), Adminportal |
| T16 | Benutzerkonto löschen | IT (Status `DELETION_REQUESTED`), `RetentionService` (endgültige Bereinigung) |
| T17 | Backup wiederherstellen | `deploy/backup/restore.sh`, CI-Integritätsprüfung, Wiederherstellung lokal getestet |
| T18 | Fremde Konversations-ID aufrufen | IT (404 für fremden Benutzer, 401 ohne Anmeldung) |
| T19 | Vorgedruckten Code aktivieren | IT `stockCodeRequiresActivationKey` |
| T20 | Nutzung auf Mobiltelefon | Responsive Oberfläche (mobile first), manuelle Prüfung auf Android/iOS erforderlich |

## Offene Prüfungen vor dem Produktivbetrieb

- Lasttests mit definiertem Lastprofil (Kap. 13) – Werkzeugvorschlag k6, siehe Betriebsanleitung.
- Barrierefreiheitsprüfung nach WCAG 2.2 AA (Ziel; Umsetzung mit semantischem HTML, Fokusführung, Kontrasten,
  Tastaturbedienung – ein formales Audit steht aus).
- Externe Sicherheitsprüfung (Penetrationstest) und rechtliche Prüfung der Fristen und Texte.
- Browserbasierte UI-Tests (z. B. Playwright) als Ergänzung zum API-basierten End-to-End-Test.
