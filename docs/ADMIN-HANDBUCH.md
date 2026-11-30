# Administratorenhandbuch

Das Administrationsportal ist unter `https://<domain>/admin/` erreichbar und als eigenständiges Frontend
ausgeliefert. Der Zugang kann zusätzlich per IP-Bereich beschränkt werden (`ADMIN_ALLOW`).

## Zugang

1. Konto mit Rolle ADMIN oder MODERATOR (der erste Administrator entsteht über `FINDME_ADMIN_EMAIL`/`_PASSWORD`).
2. Im Benutzerportal unter *Einstellungen → Zwei-Faktor-Authentifizierung* einrichten und die
   Wiederherstellungscodes sicher verwahren.
3. Ab- und erneut anmelden. Erst eine Anmeldung mit Code schaltet die Administrationsrechte frei.

Moderatoren sehen ausschließlich die Missbrauchsmeldungen.

## Dashboard

Kennzahlen (Benutzer, Gegenstände, Aufrufe, Rückgaben, offene Konversationen, offene Meldungen) und Verläufe der
letzten zwölf Monate.

## Benutzerverwaltung (ADM01–ADM09)

- Suche nach E-Mail, Name oder ID; Filter nach Status und Rolle.
- **Aktivieren / Deaktivieren / Sperren:** Sperren erfordert eine Begründung, deaktiviert alle aktiven QR-Codes des
  Benutzers, beendet offene Konversationen und alle Sitzungen (T15). Reaktivierte Konten müssen QR-Codes selbst
  wieder aktivieren; von der Administration gesperrte Codes nur durch die Administration.
- **Rollen:** MODERATOR, ADMIN. Änderungen beenden die Sitzungen des Benutzers. Die eigene Administratorrolle kann
  nicht entzogen werden.
- **Limits und Tarife:** individuelles Gegenstandslimit (überschreibt den Tarif) und Tarifwechsel.
- **Datenschutzanfragen:** „Datenauskunft exportieren“ (JSON) und „Konto löschen“ – jeweils mit Anlass/Begründung.
- Jede Ansicht und Änderung wird im Protokoll festgehalten (ADM09).

## Gegenstände und QR-Codes (Kap. 7.2)

- *Gegenstände*: Suche über alle Konten.
- *QR-Codes*: Prüfung einer Kennung (Kennung, vollständige URL oder Nummer). Anzeige von Status, Zuordnung,
  Aufrufen, Konversationen, Meldungen und Fehlversuchen bei der Aktivierung. Missbräuchliche Codes können
  deaktiviert werden; der Eigentümer kann sie dann nicht selbst reaktivieren.

## Vorratscodes

*Vorratscodes → Neue Charge*: Anzahl (bis 1 000), Art (FindMe/ContactMe), Etikettengröße, Sprache, Notiz.
Heruntergeladen wird eine ZIP-Datei mit

- `…-aufkleber.pdf` – A4-Bögen mit Aufklebern (inkl. laufender Nummer),
- `…-aktivierungsschluessel.csv` – Nummer, Kennung, URL, Aktivierungsschlüssel,
- `LIESMICH.txt`.

**Die Aktivierungsschlüssel werden nur gehasht gespeichert und können nicht erneut erzeugt werden.** Den Schlüssel
getrennt vom Aufkleber ausliefern (z. B. Verpackungsrückseite). Kundinnen und Kunden scannen den Aufkleber, melden sich
an und geben den Schlüssel ein. Nach zehn Fehlversuchen ist die Aktivierung gesperrt (Freigabe über QR-Prüfung →
Reaktivieren nach Klärung bzw. neuer Code). Bei verlorenen Lieferungen: *Freie sperren* für die Charge.

## Missbrauchsmanagement (Kap. 7.3)

1. *Missbrauchsmeldungen* nach Status filtern, Meldung öffnen.
2. „Übernehmen“ setzt den Status IN_REVIEW und weist die Meldung zu.
3. Bei Bedarf „Konversation zweckgebunden einsehen“ – nur mit Begründung; der Zugriff erscheint im
   Zugriffsprotokoll der Meldung und im Admin-Protokoll.
4. Maßnahmen: QR-Code deaktivieren, Konversation schließen, Eigentümer sperren (nur ADMIN).
5. Abschluss mit „Erledigt“ oder „Ablehnen“ und Ergebnisnotiz. Sicherheitsvorfälle so dokumentieren.

## Tarife und Kategorien

Tarife (Name, Preis, Periode, Limits, Leistungen, Sichtbarkeit) und Kategorien (Code, deutsche/englische
Bezeichnung, Sortierung, aktiv) sind ohne Codeänderung pflegbar. Ein Bezahlsystem ist in Version 1 nicht angebunden.

## Systemkonfiguration (Kap. 7.5)

Gruppiert nach Limits, Aufbewahrungsfristen, System, Sicherheit, Benachrichtigungen und öffentliche Texte. Wichtige
Schlüssel:

| Schlüssel | Bedeutung |
|---|---|
| `limits.defaultMaxItems` | Gegenstände ohne Tarif |
| `limits.messagesPerConversationPerDay`, `limits.newConversationsPerQrPerDay` | Nachrichtenlimits |
| `limits.maxUploadBytes`, `limits.maxAttachmentsPerConversation`, `limits.maxMessageLength` | Dateien und Nachrichten |
| `retention.*` | Aufbewahrungsfristen in Tagen |
| `system.maintenanceMode`, `system.maintenanceMessage` | Wartungsmodus |
| `system.supportedLanguages`, `system.registrationOpen` | Sprachen, Registrierung |
| `security.powDifficulty`, `security.loginMaxAttempts`, `security.loginLockMinutes` | Bot- und Brute-Force-Schutz |
| `notifications.scanTriggersEmail` | E-Mail beim reinen Scannen (Standard aus) |
| `text.*` | Öffentliche Texte; neue Texte z. B. `text.privacy.de`, `text.imprint.en` |

„Aufbewahrungslauf jetzt starten“ führt das Löschkonzept sofort aus.

## E-Mail-Vorlagen

Je Vorlage und Sprache Betreff und Text mit Platzhaltern (`{{link}}`, `{{item}}`, `{{hours}}` …). Vorlagen:
`VERIFY_EMAIL`, `PASSWORD_RESET`, `NEW_CONVERSATION`, `NEW_MESSAGE`, `FINDER_ACCESS`, `FINDER_RECOVER`,
`CONTACT_SHARED`, `ITEM_RETURNED`, `SECURITY_ALERT`, `SYSTEM_MESSAGE`, `QR_SCANNED`.

## Systemnachricht, Protokolle, Monitoring

- *Systemnachricht*: interne Benachrichtigung an alle aktiven Benutzer, optional per E-Mail.
- *Protokoll (Admin)*: alle administrativen Tätigkeiten mit Person, Objekt und Begründung.
- *Sicherheitsereignisse*: Anmeldungen, Fehlversuche, Sperren, 2FA- und Passwortänderungen (IP pseudonymisiert).
- Systemmonitoring über Actuator/Prometheus (siehe Betriebsanleitung).
