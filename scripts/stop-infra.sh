#!/usr/bin/env bash
# Stop Vespera's isolated MongoDB and Redis cleanly.
set -uo pipefail

if screen -ls | grep -q "[0-9]\+\.vespera-redis"; then
  redis-cli -p 6380 shutdown || true
  screen -S vespera-redis -X quit || true
  echo "stopped vespera-redis"
fi

if screen -ls | grep -q "[0-9]\+\.vespera-mongo"; then
  mongod --shutdown --config "$(cd "$(dirname "$0")/.." && pwd)/infra/mongo/mongod.conf" || true
  screen -S vespera-mongo -X quit || true
  echo "stopped vespera-mongo"
fi
