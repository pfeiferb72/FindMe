# Datenschutz- und Sicherheitskonzept

Datenschutz ist ein zentrales Produktmerkmal (Kap. 11). Dieses Dokument beschreibt die technische Umsetzung; die
rechtliche Prüfung (DSGVO, TKG, ggf. Auftragsverarbeitung) ist vor dem Produktivbetrieb durchzuführen.

## Anonymität und Pseudonymität

- **Gegenüber dem Kommunikationspartner** ist die Kommunikation anonym: Finder sehen keine Daten des Eigentümers,
  der Eigentümer sieht keine Daten des Finders – bis eine Partei ausdrücklich und nur für diese Konversation
  Kontaktdaten freigibt (Modul F). Freigaben sind jederzeit widerrufbar.
- **Gegenüber dem Betreiber** ist die Kommunikation pseudonym: Nachrichten werden gespeichert, IP-Adressen nur als
  HMAC in Sicherheitsereignissen, freiwillig hinterlegte E-Mail-Adressen von Findern werden verarbeitet.
- Private Nachrichten werden nicht routinemäßig eingesehen. Ein Zugriff ist nur für gemeldete Konversationen
  möglich, erfordert die Rolle ADMIN oder MODERATOR mit 2FA und eine Begründung und wird in `audit_logs`
  protokolliert. Das Protokoll ist in der Meldung sichtbar.

## Datensparsamkeit

| Datum | Umgang |
|---|---|
| QR-Code | enthält nur die URL mit zufälliger 128-Bit-Kennung |
| Aufrufe | ohne IP-Adresse, nur Zeitpunkt und Geräteklasse |
| Sicherheitsereignisse | IP nur als HMAC |
| Finder | keine Registrierung; E-Mail optional, für den Eigentümer unsichtbar |
| Standort | nur auf ausdrückliche Aktion, Darstellung als OpenStreetMap-Link (keine eingebetteten Kacheln) |
| Bilder | Metadaten (EXIF/GPS) werden entfernt |
| E-Mails | enthalten keine Nachrichteninhalte |
| Profil | standardmäßig für niemanden sichtbar (A05) |

Auf Finder-Seiten werden keine Tracker, keine externen Schriften, Skripte oder Karten geladen (SEC16, CSP
`default-src 'self'`).

## Löschkonzept (Kap. 11.2)

Täglicher Aufbewahrungslauf (`RetentionJob`, 03:15 UTC), Fristen in der Systemkonfiguration:

| Datenart | Standard | Einstellung |
|---|---|---|
| Offene Konversationen | 180 Tage nach letzter Aktivität | `retention.openConversationDays` |
| Geschlossene Konversationen | 90 Tage | `retention.closedConversationDays` |
| Technische Zugriffsprotokolle (Aufrufe, Sicherheitsereignisse) | 30 Tage | `retention.technicalLogDays` |
| Nicht verifizierte Konten | 30 Tage | `retention.unverifiedAccountDays` |
| Gelöschte Konten | Karenzzeit 14 Tage, max. 30 | `retention.deletedAccountDays` |
| Datensicherungen | rollierend 30 Tage | `BACKUP_RETENTION_DAYS` |
| Abgelaufene Zugangs- und Einmal-Token | laufend | – |
| Interne Benachrichtigungen | 365 Tage | – |

Mit Konversationen werden Nachrichten, Bilder (auch im Object Storage), Freigaben und Finder-Token gelöscht.
Bei der Kontolöschung (A08) werden sofort alle QR-Codes deaktiviert, offene Konversationen beendet und alle
Sitzungen beendet; nach der Karenzzeit werden Konto, Gegenstände, Codes, Konversationen und Bilder endgültig gelöscht.
Missbrauchsmeldungen bleiben ohne Personenbezug erhalten. Audit-Protokolle werden nicht automatisch gelöscht
(Nachweispflicht); eine Frist ist im Rahmen der rechtlichen Prüfung festzulegen.

## Betroffenenrechte

- Auskunft/Datenübertragbarkeit: Benutzer exportieren ihre Daten selbst (Einstellungen → „Daten exportieren“, JSON);
  Administratoren unterstützen über „Datenauskunft exportieren“ (protokolliert, ADM08).
- Löschung: Selbstbedienung in den Einstellungen bzw. durch die Administration.
- Berichtigung: Profil im Benutzerportal.

## Umsetzung der Sicherheitsanforderungen

| ID | Umsetzung |
|---|---|
| SEC01 | TLS-Terminator mit HSTS (`deploy/nginx/tls.conf.example`), Secure-Cookies |
| SEC02 | Argon2id (Spring Security `Argon2PasswordEncoder`), Passwortrichtlinie |
| SEC03 | QR-Kennungen 128 Bit aus `SecureRandom`, Finder-Token 256 Bit |
| SEC04 | Kontosperre nach 5 Fehlversuchen (15 min, konfigurierbar), Rate Limiting Login, gleiche Antwortzeit für unbekannte Konten, keine Konten-Enumeration bei Registrierung/Reset |
| SEC05 | JPA/parametrisierte SQL-Abfragen, React-Escaping, strikte CSP, CSRF-Token, `nosniff` |
| SEC06 | Rollen USER/MODERATOR/ADMIN, URL- und Methodenschutz, Besitzprüfung bei jedem Zugriff |
| SEC07 | Admin-/Moderationsrechte nur nach TOTP-Anmeldung, Wiederherstellungscodes, Wiederverwendungsschutz |
| SEC08 | Token-Bucket je Endpunktgruppe und pseudonymisierter IP |
| SEC09 | Proof-of-Work, Honeypot, Tageslimits je QR-Code und Konversation |
| SEC10 | `security_events` (Anmeldungen, Sperren, 2FA, Passwort, Aktivierungsversuche), `audit_logs` |
| SEC11/12 | Tägliche, verschlüsselte Sicherung von Datenbank und Object Storage |
| SEC13 | Dateisignatur, Größen- und Pixelgrenzen, Neukodierung |
| SEC14 | Neukodierung entfernt EXIF/GPS |
| SEC15 | Finder-Token je Konversation, Eigentümerprüfung je Aufruf, einheitliche 403/404 |
| SEC16 | Keine Drittanbieter-Ressourcen, CSP |
| SEC17 | Token nur gehasht gespeichert, ablaufend, einzeln widerrufbar, Rotation bei Wiederherstellung |
| SEC18 | siehe Betriebsanleitung (Updates, Schwachstellenprüfung) |
