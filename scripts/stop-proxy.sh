#!/usr/bin/env bash
# Stop the local nginx reverse proxy.
set -uo pipefail

if pgrep -x nginx >/dev/null; then
  nginx -s quit
  echo "nginx stopped"
else
  echo "nginx is not running"
fi
