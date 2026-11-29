# FindMe & ContactMe

Ein Angebot der **[HNP DataTech Consulting GmbH](https://hnp-datatech.at)**.

**QR-Code-basierte Plattform zur anonymen Kontaktaufnahme und Rückgabe verlorener Gegenstände.**
*Verloren. Gefunden. Verbunden. – Scan. Connect. Return.*

Gegenstände werden mit einem QR-Code gekennzeichnet, der nur eine zufällige, nicht erratbare Kennung enthält
(`https://<domain>/f/<128-Bit-Kennung>`). Wer den Code scannt, kann dem Eigentümer über den Browser anonym
schreiben – ohne App und ohne Registrierung. Der Eigentümer entscheidet selbst, ob und welche Kontaktdaten er
in einer Konversation freigibt.

| | |
|---|---|
| Backend | Java 21, Spring Boot 3.5 (modularer Monolith), Spring Security, Spring Data JPA, Flyway |
| Datenbank | PostgreSQL 16 |
| Frontend | React 19 + TypeScript (Vite), responsive Web-App/PWA, Deutsch und Englisch |
| Dateien | S3-kompatibler Object Storage (Versity S3 Gateway im Demosystem) |
| QR/PDF | ZXing, Apache PDFBox (Vektor-PDF, A4-Bögen) |
| Betrieb | Docker Compose, Nginx, Spring Boot Actuator/Prometheus, verschlüsselte Backups |

## Schnellstart (lokales Demosystem)

```bash
cp .env.example .env        # Geheimnisse ersetzen (openssl rand -base64 32)
docker compose up -d --build
```

| Dienst | Adresse |
|---|---|
| Finder-Seite und Benutzerportal | http://localhost:8088 |
| Administrationsportal | http://localhost:8088/admin/ |
| Test-Postfach (Mailpit) | http://localhost:8025 |
| API-Dokumentation (OpenAPI/Swagger) | http://localhost:8088/api/docs/ui |

**Demo-Zugänge** (nur mit `FINDME_PROFILES=demo`, niemals produktiv):

| Rolle | E-Mail | Passwort | 2FA |
|---|---|---|---|
| Eigentümer | `demo@findme.example` | `FindMe-Demo-2026!` | – |
| Administrator | `admin@findme.example` | `FindMe-Demo-2026!` | TOTP-Schlüssel `JBSWY3DPEHPK3PXP` |
| Moderator | `moderator@findme.example` | `FindMe-Demo-2026!` | TOTP-Schlüssel `JBSWY3DPEHPK3PXP` |

Den TOTP-Schlüssel in eine Authenticator-App (Aegis, FreeOTP, Google Authenticator …) eintragen.
Der Demo-Eigentümer besitzt fünf Gegenstände (Schlüsselbund *verloren*, MacBook, Fahrrad, Reisekoffer
*zurückerhalten*, Auto als ContactMe) und eine Beispielkonversation. Um die Finder-Seite auszuprobieren,
im Portal bei einem Gegenstand die QR-URL öffnen – am besten in einem privaten Browserfenster.

Ein automatischer Rauchtest des laufenden Systems: `bash deploy/smoke-test.sh`.

## Logo des Betreibers

Das Logo der HNP DataTech Consulting GmbH wird in Fußzeile, Benutzerportal und Administration angezeigt und
verlinkt auf https://hnp-datatech.at. Die Datei liegt unter `frontend/public/brand/hnp-datatech-logo.svg`
(derzeit eine Wortmarke als Platzhalter) und kann durch das offizielle Logo mit gleichem Namen ersetzt werden.
Bei einem anderen Dateiformat den Pfad in `frontend/src/components/OperatorCredit.tsx` anpassen.

## Projektstruktur

```
backend/                 Spring-Boot-Anwendung (modularer Monolith)
  src/main/java/at/findme/
    common/              Konfiguration, Sicherheit, Krypto, Rate Limiting, Einstellungen, Audit
    user/ plan/          Modul A – Benutzer, Registrierung, 2FA, Export, Löschung; Tarife
    item/                Modul B – Gegenstände und Kategorien
    qr/                  Modul C – QR-Codes, PNG/SVG/PDF, A4-Bögen, Vorratscodes, Aktivierung
    publicpage/          Modul D – öffentliche Finder-Schnittstellen, Bot-Schutz
    conversation/        Modul E/F – anonymes Nachrichtensystem, Finder-Zugang, Kontaktfreigabe
    notification/        Modul G – interne Benachrichtigungen, E-Mail-Vorlagen
    abuse/ admin/        Missbrauchsmeldungen, Administrationsschnittstellen
    retention/           Löschkonzept (täglicher Aufbewahrungslauf)
    storage/             Object Storage, Bildprüfung und Metadatenentfernung
    demo/                Demo-Daten, Bootstrap-Administrator
  src/main/resources/db/migration/   Flyway-Migrationen (Schema, Sitzungen, Referenzdaten)
frontend/                React/TypeScript – index.html (Finder + Portal), admin.html (Administration)
deploy/                  Backup-Container, TLS-Beispiel, Rauchtest
docs/                    Architektur, Betrieb, Handbücher, Datenschutz, Backup, Lizenzen, Abnahme
```

## Entwicklung

Voraussetzungen: JDK 21, Maven 3.9, Node.js 22, Docker (für PostgreSQL bzw. Testcontainers).

```bash
# Infrastruktur mit freigegebenen Ports
docker compose -f docker-compose.yml -f docker-compose.dev.yml up -d db storage mailpit

# Backend (http://localhost:8080)
cd backend
FINDME_DB_PASSWORD=<aus .env> FINDME_STORAGE_TYPE=local FINDME_COOKIE_SECURE=false \
SPRING_PROFILES_ACTIVE=demo mvn spring-boot:run

# Frontend mit API-Proxy (http://localhost:5173)
cd frontend && npm ci && npm run dev
```

Tests:

```bash
cd backend && mvn verify          # Unit- und Integrationstests (Integrationstests: Testcontainers oder FINDME_TEST_DB_URL)
cd frontend && npm run typecheck && npm test && npm run build
cd frontend && npx playwright install chromium && npm run e2e   # Browser-Tests (Smartphone + Desktop)
bash deploy/smoke-test.sh         # End-to-End gegen das laufende Compose-System
E2E_BASE_URL=http://localhost:8088 npx playwright test e2e/system.spec.ts   # Browser-E2E gegen Compose
```

Die GitHub-Actions-Pipeline (`.github/workflows/ci.yml`) baut und testet Backend und Frontend, baut alle Images,
führt Browser-Tests aus, startet das Gesamtsystem, führt den Rauchtest (inkl. Finder-Ablauf, Zugriffsschutz,
2FA-Administration) und einen Browser-Ende-zu-Ende-Test aus und prüft die verschlüsselte Datensicherung.

## Dokumentation

- [Architektur und Entscheidungen](docs/ARCHITEKTUR.md)
- [Installations- und Betriebsanleitung](docs/BETRIEB.md)
- [Backup- und Wiederherstellungskonzept](docs/BACKUP-KONZEPT.md)
- [Datenschutz- und Löschkonzept, IT-Sicherheit](docs/DATENSCHUTZ.md)
- [REST-API](docs/API.md)
- [Administratorenhandbuch](docs/ADMIN-HANDBUCH.md)
- [Benutzerhandbuch](docs/BENUTZERHANDBUCH.md)
- [Abnahmekriterien und Testabdeckung](docs/ABNAHME.md)
- [Verwendete Bibliotheken und Lizenzen](docs/LIZENZEN.md)
