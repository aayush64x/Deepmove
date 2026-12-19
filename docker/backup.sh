#!/bin/sh
# Runs in the backup container (docker-compose.yml).
# Every 24 hours: dump the deepmove database, then delete all but the newest 7 dumps.
set -e
while true; do
  file="/backups/deepmove-$(date +%Y-%m-%d-%H%M).dump"
  pg_dump --format=custom --file="$file.tmp" deepmove && mv "$file.tmp" "$file"
  echo "backup: wrote $file"
  ls -1t /backups/deepmove-*.dump | tail -n +8 | xargs -r rm --
  sleep 86400
done
