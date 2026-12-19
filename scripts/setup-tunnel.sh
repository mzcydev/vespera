#!/usr/bin/env bash
# Create the Cloudflare Tunnel and DNS route for vespera.mzcy.dev.
# Run after: cloudflared tunnel login
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
TUNNEL_NAME="${TUNNEL_NAME:-vespera}"
HOSTNAMES="${TUNNEL_HOSTNAMES:-vespera.mzcy.dev web-vespera.mzcy.dev api-vespera.mzcy.dev}"
ORIGIN="${TUNNEL_ORIGIN:-http://127.0.0.1:80}"
CERT="${HOME}/.cloudflared/cert.pem"

if [ ! -f "$CERT" ]; then
  echo "No $CERT. Run 'cloudflared tunnel login' first." >&2
  exit 1
fi

if cloudflared tunnel list 2>/dev/null | awk '{print $2}' | grep -qx "$TUNNEL_NAME"; then
  echo "tunnel '$TUNNEL_NAME' already exists"
else
  cloudflared tunnel create "$TUNNEL_NAME"
fi

TUNNEL_ID="$(cloudflared tunnel list | awk -v n="$TUNNEL_NAME" '$2 == n {print $1; exit}')"
if [ -z "$TUNNEL_ID" ]; then
  echo "Cannot find tunnel id for '$TUNNEL_NAME'" >&2
  exit 1
fi

for HOSTNAME in $HOSTNAMES; do
  cloudflared tunnel route dns "$TUNNEL_NAME" "$HOSTNAME" || true
done

mkdir -p /etc/cloudflared
{
  echo "tunnel: ${TUNNEL_ID}"
  echo "credentials-file: ${HOME}/.cloudflared/${TUNNEL_ID}.json"
  echo ""
  echo "ingress:"
  for HOSTNAME in $HOSTNAMES; do
    echo "  - hostname: ${HOSTNAME}"
    echo "    service: ${ORIGIN}"
  done
  echo "  - service: http_status:404"
} > /etc/cloudflared/config.yml

echo "wrote /etc/cloudflared/config.yml (tunnel $TUNNEL_ID -> $ORIGIN)"
echo "start it with: $ROOT/scripts/start-tunnel.sh"
