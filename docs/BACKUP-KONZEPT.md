# Backup- und Wiederherstellungskonzept

## Ziele (Kap. 13)

| Kennzahl | Ziel | Umsetzung |
|---|---|---|
| Sicherungsintervall | mindestens täglich | Dienst `backup`, Standard 02:30 UTC |
| RPO | 24 Stunden | tägliche Vollsicherung; für kleineres RPO PostgreSQL-WAL-Archivierung ergänzen |
| RTO | max. 4 Stunden | dokumentierter Wiederherstellungsablauf, getestet in der CI |
| Aufbewahrung | rollierend 30 Tage | `BACKUP_RETENTION_DAYS` |
| Verschlüsselung | SEC12 | AES-256 (openssl, PBKDF2 mit 600 000 Iterationen) |

## Umfang

1. **Datenbank** – `pg_dump` im Custom-Format (alle Tabellen inkl. Sitzungen, Einstellungen, Vorlagen).
2. **Object Storage** – Archiv des Datenvolumes des S3-Gateways (Bilder). Bei externem S3: Versionierung und
   anbieterseitige Replikation aktivieren.
3. **Konfiguration** – `.env` getrennt und sicher aufbewahren (enthält `FINDME_ENCRYPTION_KEY`; ohne diesen
   Schlüssel sind 2FA-Geheimnisse nicht entschlüsselbar).

Jede Sicherung erzeugt `findme-db-<Zeitstempel>.dump.enc`, `findme-storage-<Zeitstempel>.tar.enc` und eine
Prüfsummendatei `findme-<Zeitstempel>.sha256` im Volume `backups`.

## Auslagerung

Sicherungen müssen den Server verlassen (3-2-1-Regel), z. B. per `rclone`/`restic` in einen zweiten Object Storage
eines anderen Rechenzentrums in der EU. Da die Dateien bereits verschlüsselt sind, ist das Ziel nicht vertrauenskritisch.
Die Passphrase `BACKUP_PASSPHRASE` wird getrennt (Passwortmanager/Tresor) verwahrt.

## Wiederherstellung (T17)

```bash
# 1. Anwendung stoppen
docker compose stop backend web
# 2. Verfügbare Sicherungen anzeigen
docker compose exec backup ls -l /backups
# 3. Datenbank wiederherstellen (Prüfsummen werden kontrolliert)
docker compose exec backup restore.sh 20261127T023000Z
# 4. Bilder wiederherstellen (Storage-Volume beschreibbar einbinden)
docker compose stop storage
docker compose run --rm -v findme_storage-data:/storage backup restore.sh 20261127T023000Z
docker compose start storage
# 5. Anwendung starten und prüfen
docker compose up -d && docker compose ps
```

Auf einem neuen Server: Repository auschecken, die gesicherte `.env` einspielen, `docker compose up -d db storage backup`,
Sicherungsdateien in das Volume `findme_backups` kopieren, Schritte 3–5 ausführen.

## Test

Die CI-Pipeline erzeugt im Rauchtest eine Sicherung und prüft deren Integrität. Eine vollständige
Wiederherstellungsprobe auf einem separaten System ist mindestens quartalsweise durchzuführen und zu protokollieren.
