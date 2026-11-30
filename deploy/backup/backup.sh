#!/bin/sh
# Verschlüsselte Sicherung von Datenbank und Object Storage (SEC11, SEC12).
# Verschlüsselung: AES-256-CBC mit PBKDF2 (600 000 Iterationen) über openssl.
set -eu
STAMP=$(date -u +%Y%m%dT%H%M%SZ)
DIR="${BACKUP_DIR:-/backups}"
RETENTION="${BACKUP_RETENTION_DAYS:-30}"
mkdir -p "$DIR"
umask 077

echo "[$STAMP] Datenbanksicherung …"
PGPASSWORD="$POSTGRES_PASSWORD" pg_dump -h "${POSTGRES_HOST:-db}" -U "$POSTGRES_USER" -d "$POSTGRES_DB" -Fc --no-owner \
  | openssl enc -aes-256-cbc -pbkdf2 -iter 600000 -salt -pass env:BACKUP_PASSPHRASE -out "$DIR/findme-db-$STAMP.dump.enc"

if [ -d /storage ] && [ "$(ls -A /storage 2>/dev/null)" ]; then
  echo "[$STAMP] Sicherung des Object Storage …"
  tar -C /storage -cf - . | openssl enc -aes-256-cbc -pbkdf2 -iter 600000 -salt -pass env:BACKUP_PASSPHRASE \
    -out "$DIR/findme-storage-$STAMP.tar.enc"
fi

# Prüfsummen für die Integritätskontrolle
( cd "$DIR" && sha256sum findme-*-"$STAMP".* > "findme-$STAMP.sha256" )

# Rollierende Aufbewahrung
find "$DIR" -maxdepth 1 -type f -name 'findme-*' -mtime +"$RETENTION" -print -delete
echo "[$STAMP] Sicherung abgeschlossen"
