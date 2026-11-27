# Architektur

## Überblick

```
Browser (Finder, Eigentümer, Administration)
        │  HTTPS (TLS-Terminator vorgelagert, siehe deploy/nginx/tls.conf.example)
        ▼
  ┌──────────────┐   /, /f/*, /c/*, /app/*  → index.html (Finder + Benutzerportal)
  │ Nginx (web)  │   /admin/*               → admin.html (eigenständiges Admin-Frontend, IP-Allowlist möglich)
  └──────┬───────┘   /api/*                 → Backend
         ▼
  ┌──────────────────────────────┐      ┌────────────┐
  │ Spring Boot (modularer       │─────▶│ PostgreSQL │  Daten, Sitzungen (Spring Session JDBC)
  │ Monolith, Java 21)           │      └────────────┘
  │  Management-Port 8081:       │─────▶ S3-Gateway     Bilder (bereinigt, ohne Metadaten)
  │  Health, Prometheus          │─────▶ SMTP         E-Mail-Benachrichtigungen
  └──────────────────────────────┘
```

Gemäß Kap. 8 ist FindMe ein **modularer Monolith**: fachliche Module sind eigene Java-Pakete, werden aber als eine
Anwendung betrieben. Module greifen ausschließlich über Services aufeinander zu; Datenbankzugriffe auf fremde
Tabellen erfolgen nur in klar benannten Fällen (z. B. Kontolöschung deaktiviert QR-Codes per SQL, um zyklische
Abhängigkeiten zu vermeiden).

| Modul (Paket) | Pflichtenheft | Verantwortung |
|---|---|---|
| `user` | A | Registrierung, E-Mail-Bestätigung, Login inkl. TOTP-2FA, Passwort-Reset, Profil, Export, Löschung |
| `plan` | 12 | Tarife, Abonnements, Limit-Auflösung (individuell → Tarif → global) |
| `item` | B | Gegenstände, Kategorien, Sichtbarkeit, Verluststatus |
| `qr` | C, 7.2 | QR-Codes, PNG/SVG/PDF, A4-Bögen, Ersatzcodes, Aufrufstatistik, Vorratscodes, Aktivierung |
| `publicpage` | D | Öffentliche Finder-Seite, Kontaktaufnahme, Bot-Schutz, öffentliche Texte |
| `conversation` | E, F, 5.6 | Anonymer Chat, Finder-Zugangstoken, Wiederherstellung per E-Mail, Kontaktfreigabe |
| `notification` | G | Interne Benachrichtigungen, E-Mail-Vorlagen, Versand |
| `abuse` / `admin` | 7 | Meldungen, Moderation, Benutzer-/Code-/Tarif-/Systemverwaltung, Statistik, Protokolle |
| `retention` | 11.2 | Täglicher Aufbewahrungslauf (Löschkonzept) |
| `storage` | 13 | Object Storage, Upload-Prüfung, EXIF-Entfernung |
| `common` | 11 | Sicherheit, Krypto, Rate Limiting, Wartungsmodus, Laufzeitkonfiguration, Audit |

## Architekturentscheidungen

**ADR-1 – Serverseitige Sitzungen statt JWT.** Sitzungen liegen in PostgreSQL (Spring Session JDBC) und sind
sofort widerrufbar (Sperrung, Passwortänderung, Rollenänderung). Cookie `HttpOnly`, `Secure`, `SameSite=Lax`.
Der Principal-Name ist die stabile Benutzer-ID.

**ADR-2 – CSRF auch für öffentliche Schnittstellen.** Da Finder über Cookies authentifiziert werden, sind alle
schreibenden Aufrufe CSRF-geschützt (Cookie `XSRF-TOKEN` → Header `X-XSRF-TOKEN`).

**ADR-3 – Finder-Zugang über Geheimnis statt Konto (Kap. 5.6).** Nach der ersten Nachricht erhält der Finder ein
256-Bit-Token. Gespeichert wird nur dessen SHA-256-Hash. Es wird
(a) als HttpOnly-Cookie gesetzt, das nur für `/api/public/conversations/<id>` gilt, (b) als persönlicher Link
`/c/<id>#<token>` angezeigt – das Fragment erreicht nie Server- oder Proxy-Logs; das Frontend tauscht es gegen das
Cookie und entfernt es aus der Adresszeile –, (c) optional per E-Mail zugestellt. Über eine bestätigte E-Mail-Adresse
können neue Links angefordert werden; dabei werden alle alten Token widerrufen. Das Scannen des QR-Codes allein
liefert nie Konversationsdaten (T10). Die Konversations-ID allein gewährt keinen Zugriff (T18).

**ADR-4 – Administrationsrechte nur mit 2FA (SEC07).** Rollen `ADMIN`/`MODERATOR` werden erst nach einer Anmeldung
mit TOTP wirksam. Ohne 2FA erhält ein Administrator nur Benutzerrechte und einen Hinweis zur Einrichtung.

**ADR-5 – Datensparsame Protokollierung.** Aufrufe werden ohne IP-Adresse nur mit grober Geräteklasse gezählt.
Sicherheitsereignisse speichern die IP ausschließlich als HMAC (nicht umkehrbar ohne Serverschlüssel).

**ADR-6 – Bot-Schutz ohne Drittanbieter (SEC09).** Proof-of-Work (signierte Aufgabe, SHA-256 mit führenden
Null-Bits, Einmalverwendung) plus Honeypot-Feld und Rate Limiting. Kein Captcha-Dienst, keine externen Skripte auf
Finder-Seiten (SEC16). Die Schwierigkeit ist in der Systemkonfiguration einstellbar.

**ADR-7 – Bilder werden neu kodiert (SEC13/14).** Nur JPEG/PNG (Erkennung über Dateisignatur), Abmessungsprüfung vor
dem Dekodieren (Schutz vor Dekompressionsbomben), Skalierung auf max. 2048 px, Neukodierung ohne Metadaten
(EXIF/GPS). Auslieferung mit `nosniff`, `Content-Security-Policy: sandbox`.

**ADR-8 – Laufzeitkonfiguration in der Datenbank (Kap. 7.5).** Limits, Fristen, Texte, Wartungsmodus, Sprachen,
Bot-Schutz und E-Mail-Vorlagen werden in `system_settings`/`email_templates` gepflegt und ohne Neustart wirksam.

**ADR-9 – Vektor-Etiketten.** QR-Module werden im PDF als Rechtecke gezeichnet (verlustfrei skalierbar). Ein
Etikett enthält ausschließlich die URL mit der Kennung – keine personenbezogenen Daten, keine internen IDs.

**ADR-10 – Vorratscodes mit separatem Aktivierungsschlüssel (Kap. 7.2).** Unaktivierte Codes führen zu einer
Aktivierungsseite; ohne Schlüssel (60 Bit, nur Hash gespeichert, max. 10 Fehlversuche) ist keine Übernahme möglich.
Die Schlüssel existieren nur in der einmalig erzeugten ZIP-Datei.

**ADR-11 – Kein Nachrichtentext in E-Mails.** Benachrichtigungen enthalten nur einen Link. Neue-Nachricht-E-Mails
werden je Konversation auf eine pro 15 Minuten gedrosselt. Das bloße Scannen löst standardmäßig keine E-Mail aus.

**ADR-12 – Versionsstand.** Spring Boot 3.5 (Java 21) wurde wegen Stabilität und breiter Bibliotheksunterstützung
gewählt. Ein Wechsel auf Spring Boot 4 ist für eine Folgeversion vorgesehen (Jackson 3, Hibernate 7 prüfen).

## Datenmodell

Kerntabellen gemäß Kap. 9.1 (`V1__schema.sql`): `users`, `user_profiles`, `roles`/`user_roles`, `items`,
`item_categories`, `qr_codes`, `activation_codes`, `conversations`, `messages`, `attachments`, `contact_shares`,
`notifications`, `scan_events`, `abuse_reports`, `audit_logs`, `subscriptions`, `plans`, `system_settings`.

Ergänzend: `auth_tokens` (E-Mail-Bestätigung/Passwort-Reset, nur Hash), `user_recovery_codes`,
`finder_access_tokens`, `finder_email_tokens`, `qr_stock_batches`, `security_events`, `email_templates`,
`spring_session*`.

Interne Primärschlüssel sind `bigint`; öffentlich sichtbare Kennungen (QR-Token, Konversations-ID) sind separate,
zufällige Base62-Strings mit 128 Bit. Alle Zeitstempel sind `timestamptz` (UTC). Löschungen kaskadieren
referenziell; Meldungen behalten ihre Existenz, verlieren aber Bezüge (`on delete set null`).

## Statusmodell eines Gegenstands

```
NORMAL ──„Als verloren melden“──▶ LOST ──„Zurückerhalten“──▶ RETURNED
   ▲                                                         │
   └──────────────────────„Status zurücksetzen“───────────────┘
```

Eine Kontaktaufnahme ist in jedem Status möglich, solange Gegenstand und QR-Code aktiv sind (Kap. 5.2).
ContactMe-Gegenstände haben keinen Verluststatus.

## Skalierung und Erweiterbarkeit

- Das Backend ist zustandslos bis auf das Rate Limiting (In-Memory-Token-Bucket) und die Einmalverwendungsliste des
  Bot-Schutzes. Für mehrere Instanzen ist ein gemeinsamer Speicher (z. B. Redis) vorzusehen; die Schnittstellen sind
  gekapselt (`RateLimiter`, `ProofOfWork`).
- Sitzungen liegen bereits in der Datenbank; Bilder im Object Storage.
- Indizes auf allen Fremdschlüsseln und Suchpfaden; Auslegungsziel 100 000 Konten ist mit einer PostgreSQL-Instanz
  gut erreichbar.
- Erweiterungen der Ausbaustufen 2–4 (Zahlungen, Mandanten, API-Schlüssel, Fundnetzwerk) finden in `plans`,
  `subscriptions` und den Modulgrenzen Platz.
