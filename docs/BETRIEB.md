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
(nur mit Demo-Profil).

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

## HTTPS (SEC01)

Der Dienst `web` spricht intern HTTP auf Port 8080. Für den Produktivbetrieb einen TLS-Terminator vorschalten
(Beispiel: `deploy/nginx/tls.conf.example` mit HSTS und Weiterleitung von HTTP auf HTTPS), alternativ Traefik/Caddy
oder den Load Balancer des Hosters. Der Terminator muss `X-Forwarded-For` und `X-Forwarded-Proto` setzen.

## Produktions-Checkliste

- [ ] Alle Geheimnisse in `.env` ersetzt, Datei nur für root lesbar
- [ ] `FINDME_PROFILES` leer, `FINDME_COOKIE_SECURE=true`, `FINDME_SWAGGER_ENABLED=false`
- [ ] Endgültige Domain in `FINDME_PUBLIC_BASE_URL`
- [ ] TLS-Terminator mit HSTS, Port 8088 nicht öffentlich erreichbar
- [ ] Mailpit-Dienst entfernt, echter SMTP konfiguriert (SPF/DKIM/DMARC der Absenderdomain)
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
