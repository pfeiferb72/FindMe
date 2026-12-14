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

### 1. Voraussetzungen

- **Git**
- **Docker** mit Docker Compose v2 (Docker Desktop unter Windows/macOS, Docker Engine unter Linux)
- freie Ports **8088** (Web) und **8025** (Test-Postfach)

Java, Maven und Node.js sind für den Betrieb **nicht** nötig – gebaut wird in den Docker-Containern.

### 2. Version mit Git herunterladen

```bash
git clone https://github.com/pfeiferb72/FindMe.git
cd FindMe
```

Bereits geklont? Dann genügt:

```bash
cd FindMe
git checkout main
git pull
```

### 3. Konfiguration anlegen

```bash
cp .env.example .env          # Windows (PowerShell): Copy-Item .env.example .env
```

Für einen lokalen Test funktionieren die Werte aus `.env.example` unverändert. Vor einem echten Betrieb alle
Geheimnisse ersetzen (`openssl rand -base64 32`) und `FINDME_PROFILES` leeren – siehe
[Betriebsanleitung](docs/BETRIEB.md).

### 4. Bauen und starten

```bash
docker compose up -d --build
```

Der erste Build dauert einige Minuten (Maven- und npm-Abhängigkeiten werden geladen). Danach:

```bash
docker compose ps                     # Status – alle Dienste "running" bzw. "healthy"
docker compose logs -f backend        # Protokoll des Backends verfolgen
bash deploy/smoke-test.sh             # optional: automatischer Rauchtest des laufenden Systems
```

Aktualisieren auf eine neue Version:

```bash
git pull
docker compose up -d --build
```

Stoppen bzw. alles zurücksetzen:

```bash
docker compose down                   # stoppen, Daten bleiben erhalten
docker compose down -v                # stoppen und ALLE Daten löschen (Datenbank, Dateien, Backups)
```

### 5. Adressen

| Was | Adresse |
|---|---|
| Finder-Seite und Benutzerportal | http://localhost:8088 |
| Administration | http://localhost:8088/admin/ |
| Test-Postfach für die E-Mails (Mailpit) | http://localhost:8025 |
| API-Dokumentation (OpenAPI/Swagger) | http://localhost:8088/api/docs/ui |

Alle E-Mails (Registrierung, Passwort vergessen, neue Nachricht …) landen im Demosystem im Test-Postfach und
werden nicht wirklich verschickt.

**QR-Codes mit dem Smartphone testen:** Die QR-Codes enthalten die Adresse aus `FINDME_PUBLIC_BASE_URL`.
Mit `localhost` funktionieren sie nur am selben Rechner. Für Tests mit dem Handy im selben WLAN in der `.env`
die IP-Adresse des Rechners eintragen, z. B. `FINDME_PUBLIC_BASE_URL=http://192.168.1.20:8088`, und
`docker compose up -d` erneut ausführen.

### 6. Zugriffsarten

| Wer | Zugang | Anmeldung | Was ist möglich |
|---|---|---|---|
| **Finder** | QR-Code scannen oder Link `/f/<Kennung>` öffnen | keine – anonym, ohne App und ohne Konto | Nachricht an den Eigentümer schreiben, Foto anhängen, Konversation über den persönlichen Link `/c/…` fortsetzen, optional per E-Mail benachrichtigen lassen, Missbrauch melden |
| **Eigentümer** (Benutzer) | Benutzerportal http://localhost:8088 | E-Mail + Passwort, optional 2FA | Gegenstände anlegen (FindMe und ContactMe), QR-Codes und Etiketten (PNG/SVG/PDF) erzeugen, Vorratscodes aktivieren, Status „verloren“ setzen, mit Findern schreiben, Kontaktdaten gezielt freigeben, Statistik, Datenexport, Konto löschen |
| **Moderator** | Administration http://localhost:8088/admin/ | E-Mail + Passwort + **2FA verpflichtend** | ausschließlich Missbrauchsmeldungen bearbeiten |
| **Administrator** | Administration http://localhost:8088/admin/ | E-Mail + Passwort + **2FA verpflichtend** | Benutzer, Rollen, Gegenstände und Codes, Meldungen, Kategorien, Tarife, Texte und E-Mail-Vorlagen, Systemeinstellungen, Wartungsmodus, Audit-Protokoll, Statistik |
| **Programme** | REST-API unter `/api/…` | Sitzungs-Cookie + CSRF-Token (wie das Frontend) | alle Funktionen des Portals; Beschreibung in der API-Dokumentation |
| **Monitoring** | `/actuator/health`, `/actuator/prometheus` | nur intern im Docker-Netz | Gesundheitsstatus, Kennzahlen für Prometheus |

Der Administrationsbereich lässt sich zusätzlich auf IP-Bereiche beschränken (`ADMIN_ALLOW` in der `.env`).

### 7. Demo-Zugänge

Nur mit `FINDME_PROFILES=demo` (Standard in `.env.example`), **niemals produktiv** verwenden:

| Rolle | E-Mail | Passwort | 2FA |
|---|---|---|---|
| Eigentümer | `demo@findme.example` | `FindMe-Demo-2026!` | – |
| Administrator | `admin@findme.example` | `FindMe-Demo-2026!` | TOTP-Schlüssel `JBSWY3DPEHPK3PXP` |
| Moderator | `moderator@findme.example` | `FindMe-Demo-2026!` | TOTP-Schlüssel `JBSWY3DPEHPK3PXP` |

Den TOTP-Schlüssel in eine Authenticator-App (Aegis, FreeOTP, Google oder Microsoft Authenticator …) als
„Schlüssel manuell eingeben“ eintragen; die App liefert dann den sechsstelligen Code für die Anmeldung.

Der Demo-Eigentümer besitzt fünf Gegenstände (Schlüsselbund *verloren*, MacBook, Fahrrad, Reisekoffer
*zurückerhalten*, Auto als ContactMe) und eine Beispielkonversation. Um die Finder-Seite auszuprobieren,
im Portal bei einem Gegenstand die QR-URL öffnen – am besten in einem privaten Browserfenster, damit man nicht
gleichzeitig als Eigentümer angemeldet ist.

### Profil „hnp“ – Testsystem auf einem Server

Für einen öffentlich erreichbaren Testserver **nicht** das Demo-Profil verwenden (dessen Zugangsdaten stehen in
dieser README), sondern das Profil `hnp`. Es legt nur die Konten an, deren Zugangsdaten in der `.env` stehen:

```bash
FINDME_PROFILES=hnp
FINDME_ADMIN_EMAIL=admin@hnp-datatech.at
FINDME_ADMIN_PASSWORD=<eigenes Passwort>
FINDME_TEST_USER_EMAIL=test@hnp-datatech.at
FINDME_TEST_USER_PASSWORD=<eigenes Passwort>
```

- **Administrator:** Bei der ersten Anmeldung im Portal unter *Einstellungen* die Zwei-Faktor-Authentifizierung mit
  der eigenen Authenticator-App einrichten, danach ist die Administration unter `/admin/` nutzbar.
- **Testbenutzer:** sofort aktiv (keine Bestätigungs-E-Mail), Tarif Premium, mit einem FindMe- („Laptop (Test)“)
  und einem ContactMe-Gegenstand („Firmenauto (Test)“).
- Passwörter: mindestens 10 Zeichen, Buchstaben und Ziffern/Sonderzeichen. Erfüllt ein Passwort die Regeln nicht,
  wird das Konto nicht angelegt und das Backend-Protokoll nennt den Grund.
- Vorhandene Konten werden nie verändert. Ein späterer Passwortwechsel erfolgt in der Anwendung (*Einstellungen*).

Wechsel von `demo` auf `hnp` (löscht alle Daten, inkl. der Demo-Konten):

```bash
docker compose down -v
docker compose up -d --build
```

### Produktivbetrieb (echte E-Mails, HTTPS)

Für den Echtbetrieb in der `.env`:

```bash
COMPOSE_PROFILES=https                       # HTTPS mit automatischem Zertifikat, kein Test-Postfach
FINDME_DOMAIN=findme.hnp-datatech.at         # DNS-A-Eintrag auf den Server, Ports 80/443 offen
FINDME_PUBLIC_BASE_URL=https://findme.hnp-datatech.at
FINDME_COOKIE_SECURE=true
FINDME_HTTP_PORT=127.0.0.1:8088
FINDME_PROFILES=                             # keine Demo-/Testkonten
FINDME_SWAGGER_ENABLED=false

FINDME_SMTP_HOST=smtp.office365.com          # Mailserver des Absenderpostfachs
FINDME_SMTP_PORT=587
FINDME_SMTP_USER=no-reply@hnp-datatech.at
FINDME_SMTP_PASSWORD=<Passwort>
FINDME_SMTP_AUTH=true
FINDME_SMTP_STARTTLS=true
FINDME_MAIL_FROM=FindMe & ContactMe <no-reply@hnp-datatech.at>
```

Danach `docker compose up -d --build`, in der Administration unter *E-Mail-Vorlagen* eine **Test-E-Mail** senden.
Details, Anbieter-Einstellungen und Checkliste: [Betriebsanleitung](docs/BETRIEB.md).

### 8. Häufige Probleme

| Problem | Lösung |
|---|---|
| `port is already allocated` | Port in `.env` ändern (`FINDME_HTTP_PORT=8090`) und `FINDME_PUBLIC_BASE_URL` anpassen |
| Seite lädt nicht direkt nach dem Start | Das Backend braucht ca. 30–60 s; Status mit `docker compose ps` prüfen |
| Anmeldung schlägt sofort fehl | Browser-Cookies für `localhost` löschen; bei HTTP muss `FINDME_COOKIE_SECURE=false` sein |
| 2FA-Code wird abgelehnt | Uhrzeit von Rechner bzw. Handy prüfen (TOTP ist zeitbasiert) |
| Demo-Benutzer fehlen | `FINDME_PROFILES=demo` in `.env` setzen und `docker compose up -d` |
| Profil `hnp`: Konto fehlt | `docker compose logs backend \| grep hnp` – meist fehlender Eintrag oder zu schwaches Passwort |
| Test-Postfach am Server | ist nur lokal erreichbar: `ssh -L 8025:localhost:8025 <server>`, dann http://localhost:8025 |
| E-Mails kommen nicht an | `docker compose logs backend \| grep -i mail`, Test-E-Mail in der Administration, Spam-Ordner prüfen |
| Backend startet nicht: „Demo-Profil … nur für lokale Adressen“ | Auf Servern `FINDME_PROFILES=hnp` oder leer verwenden |

## Logo des Betreibers

Das Logo der HNP DataTech Consulting GmbH wird in Fußzeile, Benutzerportal und Administration angezeigt und
verlinkt auf https://hnp-datatech.at. Die Datei liegt unter `frontend/public/brand/hnp-datatech-logo.png`
(offizielles Logo, transparenter Hintergrund). Für ein neues Logo die Datei gleichen Namens ersetzen; bei einem
anderen Dateiformat den Pfad in `frontend/src/components/OperatorCredit.tsx` anpassen.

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
