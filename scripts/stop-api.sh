#!/usr/bin/env bash
# Stop the Vespera control server.
set -uo pipefail

if screen -ls | grep -q "[0-9]\+\.vespera-api"; then
  screen -S vespera-api -X quit
  echo "stopped vespera-api"
else
  echo "vespera-api is not running"
fi
