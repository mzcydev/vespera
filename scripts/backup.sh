#!/usr/bin/env bash
# Create one encrypted backup of the Vespera MongoDB database (port 27018).
# Environment:
#   BACKUP_DIR          output folder (default: infra/backups)
#   BACKUP_KEY_FILE     passphrase file (default: $BACKUP_DIR/backup.key)
#   BACKUP_PASSPHRASE   passphrase value; overrides the key file
#   BACKUP_KEEP_DAYS    delete older backups after this many days (default: 14)
#   BACKUP_REMOTE       rclone remote path; uploads the backup when rclone is installed
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
BACKUP_DIR="${BACKUP_DIR:-$ROOT/infra/backups}"
MONGO_PORT="${MONGO_PORT:-27018}"
DB="${MONGO_DB:-vespera}"
KEEP_DAYS="${BACKUP_KEEP_DAYS:-14}"
KEY_FILE="${BACKUP_KEY_FILE:-$BACKUP_DIR/backup.key}"

mkdir -p "$BACKUP_DIR"
chmod 700 "$BACKUP_DIR"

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
    umask 077
    openssl rand -base64 48 > "$KEY_FILE"
    echo "Generated new backup key: $KEY_FILE"
    echo "Copy this file to a safe place. Without it, backups cannot be restored."
  fi
  PASSPHRASE_FILE="$KEY_FILE"
fi

STAMP="$(date -u +%Y%m%d-%H%M%S)"
NAME="vespera-$STAMP.archive.gz.enc"
OUT="$BACKUP_DIR/$NAME"

mongodump --host 127.0.0.1 --port "$MONGO_PORT" --db "$DB" --archive="$TMP/dump.archive" --quiet
gzip -c "$TMP/dump.archive" \
  | openssl enc -aes-256-cbc -pbkdf2 -iter 200000 -salt -pass "file:$PASSPHRASE_FILE" -out "$OUT"
chmod 600 "$OUT"
( cd "$BACKUP_DIR" && sha256sum "$NAME" > "$NAME.sha256" )
echo "Backup written: $OUT ($(du -h "$OUT" | cut -f1))"

find "$BACKUP_DIR" -maxdepth 1 -type f -name 'vespera-*.archive.gz.enc*' -mtime +"$KEEP_DAYS" -delete

if [ -n "${BACKUP_REMOTE:-}" ]; then
  if command -v rclone >/dev/null 2>&1; then
    rclone copy "$OUT" "$BACKUP_REMOTE"
    rclone copy "$OUT.sha256" "$BACKUP_REMOTE"
    echo "Uploaded to $BACKUP_REMOTE"
  else
    echo "WARN: BACKUP_REMOTE is set but rclone is not installed; skipped upload" >&2
  fi
fi
