#!/usr/bin/env bash
# Run scripts/backup.sh in a screen session once at start, then every BACKUP_INTERVAL_SECONDS (default 86400 = 1 day).
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
mkdir -p "$ROOT/infra/logs"
INTERVAL="${BACKUP_INTERVAL_SECONDS:-86400}"

if screen -ls | grep -q "[0-9]\+\.vespera-backup"; then
  echo "vespera-backup already running"
  exit 0
fi

screen -dmS vespera-backup bash -c "while true; do \"$ROOT/scripts/backup.sh\" >> \"$ROOT/infra/logs/backup.log\" 2>&1 || true; sleep $INTERVAL; done"
echo "started vespera-backup (every ${INTERVAL}s); log: infra/logs/backup.log"
