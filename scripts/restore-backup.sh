#!/usr/bin/env bash
# Restore a Vespera backup made by scripts/backup.sh.
# Usage: scripts/restore-backup.sh <backup.archive.gz.enc> [--drop]
#   --drop  remove existing documents in each collection before inserting
# Environment:
#   BACKUP_KEY_FILE     passphrase file (default: infra/backups/backup.key)
#   BACKUP_PASSPHRASE   passphrase value; overrides the key file
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
BACKUP_DIR="${BACKUP_DIR:-$ROOT/infra/backups}"
MONGO_PORT="${MONGO_PORT:-27018}"
DB="${MONGO_DB:-vespera}"
KEY_FILE="${BACKUP_KEY_FILE:-$BACKUP_DIR/backup.key}"

if [ $# -lt 1 ]; then
  echo "Usage: $0 <backup.archive.gz.enc> [--drop]" >&2
  exit 2
fi
FILE="$1"; shift
DROP=""
for arg in "$@"; do
  case "$arg" in
    --drop) DROP="--drop" ;;
    *) echo "Unknown option: $arg" >&2; exit 2 ;;
  esac
done
if [ ! -f "$FILE" ]; then
  echo "Backup file not found: $FILE" >&2
  exit 1
fi

TMP="$(mktemp -d)"
PASS_TMP=""
cleanup() {
  rm -rf "$TMP"
  if [ -n "$PASS_TMP" ]; then rm -f "$PASS_TMP"; fi
}
trap cleanup EXIT

if [ -n "${BACKUP_PASSPHRASE:-}" ]; then
  PASS_TMP="$(mktemp)"
  chmod 600 "$PASS_TMP"
  printf '%s' "$BACKUP_PASSPHRASE" > "$PASS_TMP"
  PASSPHRASE_FILE="$PASS_TMP"
else
  if [ ! -s "$KEY_FILE" ]; then
    echo "Backup key not found: $KEY_FILE (set BACKUP_PASSPHRASE or BACKUP_KEY_FILE)" >&2
    exit 1
  fi
  PASSPHRASE_FILE="$KEY_FILE"
fi

if [ -f "$FILE.sha256" ]; then
  ( cd "$(dirname "$FILE")" && sha256sum -c "$(basename "$FILE").sha256" )
fi

openssl enc -d -aes-256-cbc -pbkdf2 -iter 200000 -pass "file:$PASSPHRASE_FILE" -in "$FILE" \
  | gunzip -c > "$TMP/dump.archive"

ARGS=(--host 127.0.0.1 --port "$MONGO_PORT" --archive="$TMP/dump.archive" --nsInclude "$DB.*")
[ -n "$DROP" ] && ARGS+=(--drop)
mongorestore "${ARGS[@]}"
echo "Restore complete for database $DB on port $MONGO_PORT"
