#!/usr/bin/env bash
# Stop the Cloudflare Tunnel screen session.
set -uo pipefail

if screen -ls | grep -q "[0-9]\+\.vespera-tunnel"; then
  screen -S vespera-tunnel -X quit
  echo "stopped vespera-tunnel"
else
  echo "vespera-tunnel is not running"
fi
