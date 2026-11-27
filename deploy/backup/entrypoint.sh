#!/bin/sh
# Führt die Datensicherung täglich zur konfigurierten Uhrzeit (UTC) aus (SEC11, RPO 24 h).
set -eu
: "${BACKUP_PASSPHRASE:?BACKUP_PASSPHRASE muss gesetzt sein}"
BACKUP_TIME="${BACKUP_TIME:-02:30}"
echo "FindMe-Backup aktiv – tägliche Sicherung um ${BACKUP_TIME} UTC, Aufbewahrung ${BACKUP_RETENTION_DAYS:-30} Tage"
if [ "${BACKUP_ON_START:-false}" = "true" ]; then
  /usr/local/bin/backup.sh || echo "Erste Sicherung fehlgeschlagen"
fi
while true; do
  now=$(date -u +%s)
  target=$(date -u -d "$(date -u +%Y-%m-%d) ${BACKUP_TIME}" +%s 2>/dev/null || date -u -D "%Y-%m-%d %H:%M" -d "$(date -u +%Y-%m-%d) ${BACKUP_TIME}" +%s)
  [ "$target" -le "$now" ] && target=$((target + 86400))
  sleep $((target - now))
  /usr/local/bin/backup.sh || echo "Sicherung fehlgeschlagen: $(date -u)"
done
