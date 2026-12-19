#!/usr/bin/env bash
# Start the Cloudflare Tunnel in a screen session.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
mkdir -p "$ROOT/infra/logs"

if [ ! -f /etc/cloudflared/config.yml ]; then
  echo "No /etc/cloudflared/config.yml. Run scripts/setup-tunnel.sh first." >&2
  exit 1
fi

if screen -ls | grep -q "[0-9]\+\.vespera-tunnel"; then
  screen -S vespera-tunnel -X quit
  sleep 1
fi

screen -dmS vespera-tunnel bash -c "exec cloudflared tunnel --config /etc/cloudflared/config.yml --no-autoupdate run >> '$ROOT/infra/logs/tunnel.log' 2>&1"
echo "started vespera-tunnel"
