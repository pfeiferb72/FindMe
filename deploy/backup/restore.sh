#!/bin/sh
# Wiederherstellung (T17, RTO ≤ 4 h). Aufruf im Backup-Container:
#   restore.sh 20261127T023000Z
# Die Anwendung (Dienst „backend“) sollte währenddessen gestoppt sein.
set -eu
STAMP="${1:?Zeitstempel der Sicherung angeben, z. B. 20261127T023000Z}"
DIR="${BACKUP_DIR:-/backups}"
cd "$DIR"
sha256sum -c "findme-$STAMP.sha256"

echo "Datenbank wird wiederhergestellt …"
openssl enc -d -aes-256-cbc -pbkdf2 -iter 600000 -pass env:BACKUP_PASSPHRASE -in "findme-db-$STAMP.dump.enc" \
  | PGPASSWORD="$POSTGRES_PASSWORD" pg_restore -h "${POSTGRES_HOST:-db}" -U "$POSTGRES_USER" -d "$POSTGRES_DB" \
      --clean --if-exists --no-owner --single-transaction

if [ -f "findme-storage-$STAMP.tar.enc" ]; then
  if [ ! -w /storage ]; then
    echo "Hinweis: /storage ist schreibgeschützt eingebunden – für die Wiederherstellung mit Schreibrechten starten:"
    echo "  docker compose run --rm -v findme_storage-data:/storage backup restore.sh $STAMP"
    exit 2
  fi
  echo "Object Storage wird wiederhergestellt …"
  openssl enc -d -aes-256-cbc -pbkdf2 -iter 600000 -pass env:BACKUP_PASSPHRASE -in "findme-storage-$STAMP.tar.enc" \
    | tar -C /storage -xf -
fi
echo "Wiederherstellung abgeschlossen."
