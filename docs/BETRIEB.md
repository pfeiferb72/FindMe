# Installations- und Betriebsanleitung

## Voraussetzungen

- Linux-Server (Hosting in der EU), Docker Engine ≥ 24 mit Compose-Plugin
- DNS-Eintrag für die öffentliche Domain, TLS-Zertifikat (z. B. Let's Encrypt)
- SMTP-Zugang für den E-Mail-Versand
- Optional externer S3-kompatibler Object Storage (sonst Versity S3 Gateway im Compose-Verbund)

## Installation

```bash
git clone https://github.com/pfeiferb72/FindMe.git && cd FindMe
cp .env.example .env
# Geheimnisse erzeugen und eintragen:
openssl rand -base64 32   # FINDME_ENCRYPTION_KEY
openssl rand -base64 32   # FINDME_HMAC_SECRET
docker compose up -d --build
```

Nach dem Start: `docker compose ps` (alle Dienste *healthy*), danach `bash deploy/smoke-test.sh`
(nur mit Demo-Profil). Für den Produktivbetrieb die Abschnitte *E-Mail-Versand* und *HTTPS* sowie die
Produktions-Checkliste beachten.

## Konfiguration (`.env`)

| Variable | Bedeutung |
|---|---|
| `FINDME_PUBLIC_BASE_URL` | Öffentliche Adresse, z. B. `https://findme.example`. **Wird in jeden QR-Code gedruckt** – vor dem Druck festlegen. |
| `FINDME_COOKIE_SECURE` | In Produktion `true` (Cookies nur über HTTPS). |
| `FINDME_PROFILES` | `demo` legt Demo-Konten an. In Produktion leer lassen. |
| `FINDME_ENCRYPTION_KEY` | 32 Byte Base64, verschlüsselt TOTP-Geheimnisse (AES-256-GCM). **Nicht verlieren und nicht ändern** – sonst müssen alle Benutzer 2FA neu einrichten. |
| `FINDME_HMAC_SECRET` | ≥ 32 Byte, signiert Bot-Schutz-Aufgaben und pseudonymisiert IP-Adressen. |
| `POSTGRES_*` | Datenbank. |
| `S3_ACCESS_KEY`, `S3_SECRET_KEY`, `FINDME_S3_*` | Object Storage. Für externen S3: `FINDME_S3_ENDPOINT`, `FINDME_S3_PATH_STYLE=false`, Zugangsdaten; dann serverseitige Verschlüsselung (SSE-S3) aktiv. |
| `FINDME_SMTP_*`, `FINDME_MAIL_FROM` | E-Mail-Versand (STARTTLS/Auth aktivieren). |
| `FINDME_ADMIN_EMAIL`, `FINDME_ADMIN_PASSWORD` | Erster Administrator (wird nur angelegt, wenn noch keiner existiert). Nach der ersten Anmeldung im Portal 2FA einrichten, ab- und wieder anmelden. |
| `ADMIN_ALLOW` | IP-Bereich für `/admin/` und `/api/admin/`, z. B. `10.0.0.0/8` (Standard `all`). |
| `BACKUP_*` | Passphrase, Uhrzeit (UTC) und Aufbewahrung der Datensicherung. |

Weitere Backend-Parameter (Umgebungsvariablen): `FINDME_DB_POOL`, `FINDME_SWAGGER_ENABLED` (in Produktion `false`
empfohlen), `FINDME_RATE_LIMIT_DISABLED` (nur Tests). Fachliche Parameter (Limits, Fristen, Texte, Wartungsmodus,
Sprachen, Bot-Schutz) werden im Administrationsbereich gepflegt.

## E-Mail-Versand (echter Mailserver)

Ohne Profil `mailpit` versendet das System echte E-Mails über den in der `.env` eingetragenen SMTP-Server
(Registrierung, Passwort vergessen, neue Nachricht, Kontaktfreigabe, Systemnachrichten …).

| Variable | Bedeutung |
|---|---|
| `FINDME_SMTP_HOST`, `FINDME_SMTP_PORT` | Mailserver und Port |
| `FINDME_SMTP_USER`, `FINDME_SMTP_PASSWORD` | Zugangsdaten des Postfachs |
| `FINDME_SMTP_AUTH` | `true` bei Anmeldung am Mailserver (Regelfall) |
| `FINDME_SMTP_STARTTLS` | `true` für Port 587 (TLS wird erzwungen, kein Rückfall auf Klartext) |
| `FINDME_SMTP_SSL` | `true` für Port 465 (SMTPS) |
| `FINDME_MAIL_FROM` | Absender, z. B. `FindMe & ContactMe <no-reply@hnp-datatech.at>` – muss zum Postfach passen bzw. vom Mailserver erlaubt sein |

Typische Einstellungen:

| Anbieter | Host | Port | Hinweise |
|---|---|---|---|
| Microsoft 365 / Exchange Online | `smtp.office365.com` | 587, STARTTLS | „Authentifiziertes SMTP“ für das Postfach im Admin-Center aktivieren |
| Google Workspace | `smtp.gmail.com` | 587, STARTTLS | App-Passwort verwenden |
| Webhoster / eigener Mailserver | laut Anbieter | 587 STARTTLS oder 465 SSL | Postfach-Zugangsdaten |
| Versanddienst (z. B. Brevo, Mailjet, Amazon SES) | laut Anbieter | 587, STARTTLS | eigene SMTP-Zugangsdaten, Absenderdomain verifizieren |

Damit E-Mails nicht im Spam landen, müssen für die Absenderdomain **SPF**, **DKIM** und **DMARC** im DNS eingerichtet
sein (Vorgaben des Mail-Anbieters).

Prüfen:

- Beim Start protokolliert das Backend, ob der Mailserver erreichbar ist und die Anmeldung funktioniert:
  `docker compose logs backend | grep -i mailserver`
- Administration → *E-Mail-Vorlagen* → **Test-E-Mail senden** zeigt bei Fehlern die Antwort des Mailservers
  (z. B. `535 Authentication failed`).
- Vorübergehende Fehler des Mailservers werden automatisch wiederholt (3 Versuche); endgültige Fehler stehen im
  Backend-Protokoll („endgültig nicht zugestellt“).

## HTTPS (SEC01)

Empfohlen: der mitgelieferte Dienst `https` (Caddy). Er holt und erneuert das Zertifikat von Let's Encrypt
automatisch, leitet HTTP auf HTTPS um und setzt HSTS.

1. DNS-A-Eintrag der Domain (z. B. `findme.hnp-datatech.at`) auf die Server-IP setzen.
2. Ports **80 und 443** in der Firewall (auch beim Hoster) öffnen.
3. In der `.env`:
   ```bash
   COMPOSE_PROFILES=https
   FINDME_DOMAIN=findme.hnp-datatech.at
   FINDME_PUBLIC_BASE_URL=https://findme.hnp-datatech.at
   FINDME_COOKIE_SECURE=true
   FINDME_HTTP_PORT=127.0.0.1:8088      # Port 8088 nicht mehr öffentlich
   ```
4. `docker compose up -d` – das Zertifikat ist nach wenigen Sekunden aktiv (`docker compose logs https`).

Die echte Client-IP (Rate Limiting, IP-Beschränkung der Administration) wird vom Proxy übernommen. Alternativ kann
ein eigener TLS-Terminator vorgeschaltet werden (Beispiel `deploy/nginx/tls.conf.example`); er muss
`X-Forwarded-For` und `X-Forwarded-Proto` setzen.

## Produktions-Checkliste

- [ ] Alle Geheimnisse in `.env` ersetzt, Datei nur für root lesbar
- [ ] `FINDME_PROFILES` leer (das Demo-Profil startet auf öffentlichen Adressen nicht), `FINDME_COOKIE_SECURE=true`,
      `FINDME_SWAGGER_ENABLED=false`
- [ ] Endgültige Domain in `FINDME_PUBLIC_BASE_URL`
- [ ] `COMPOSE_PROFILES=https` (ohne `mailpit`), `FINDME_HTTP_PORT=127.0.0.1:8088`
- [ ] Echter SMTP konfiguriert, Test-E-Mail aus der Administration angekommen, SPF/DKIM/DMARC der Absenderdomain
- [ ] Administrator angelegt, 2FA aktiv, `ADMIN_ALLOW` eingeschränkt
- [ ] Datenschutzerklärung und Impressum gepflegt (`text.privacy.de/en`, `text.imprint.de/en`)
- [ ] Aufbewahrungsfristen rechtlich geprüft (Kap. 11.2)
- [ ] Backups außerhalb des Servers gespiegelt und Wiederherstellung getestet
- [ ] Monitoring/Alarmierung eingerichtet

## Monitoring

Der Management-Port 8081 des Backends ist nur im internen Docker-Netz erreichbar:

- `GET /actuator/health/liveness`, `/actuator/health/readiness` – auch für Container-Healthchecks
- `GET /actuator/prometheus` – Metriken (HTTP-Latenzen, JVM, Hikari-Pool, Tomcat)

Prometheus im selben Netz: Ziel `backend:8081`, Pfad `/actuator/prometheus`. Empfohlene Alarme: Readiness,
5xx-Rate, p95-Latenz `/api/**` > 500 ms (NFA), Plattenplatz von Datenbank- und Backup-Volume, Alter der letzten
Sicherung.

## Betrieb

| Aufgabe | Befehl |
|---|---|
| Logs | `docker compose logs -f backend` |
| Aktualisieren | `git pull && docker compose up -d --build` (Flyway migriert automatisch) |
| Wartungsmodus | Administration → Systemkonfiguration → `system.maintenanceMode` |
| Aufbewahrungslauf sofort | Administration → Systemkonfiguration → „Aufbewahrungslauf jetzt starten“ |
| Sicherung sofort | `docker compose exec backup backup.sh` |
| Wiederherstellung | siehe [BACKUP-KONZEPT.md](BACKUP-KONZEPT.md) |

Sicherheitsupdates (SEC18): Basis-Images und Abhängigkeiten regelmäßig aktualisieren (`docker compose build --pull`),
Dependabot bzw. `mvn versions:display-dependency-updates` / `npm outdated` nutzen und eine Schwachstellenprüfung
(z. B. OWASP Dependency-Check, Trivy) in die Pipeline aufnehmen.

## Mehrere Backend-Instanzen

Sitzungen und Daten sind geteilt. Rate Limiting und Bot-Schutz-Einmalverwendung sind derzeit instanzlokal; bei
horizontaler Skalierung auf einen gemeinsamen Speicher (Redis) umstellen oder Sticky Sessions am Load Balancer
verwenden.

## Lasttests

Die Leistungsanforderungen (Kap. 13) sind mit einem abgestimmten Lastprofil zu prüfen, z. B. mit k6:
Finder-Seite (`GET /api/public/f/{token}`), Kontaktaufnahme, Nachrichtenabruf, Dashboard. Zielwerte: p95 < 500 ms,
QR-Auflösung < 1 s, Finder-Seite < 2 s Ladezeit.
