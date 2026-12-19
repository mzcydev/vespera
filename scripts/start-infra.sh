#!/usr/bin/env bash
# Start Vespera's isolated MongoDB (27018) and Redis (6380) in screen sessions.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
mkdir -p "$ROOT/infra/data/mongo" "$ROOT/infra/data/redis" "$ROOT/infra/logs"

start() {
  local name="$1"; shift
  if screen -ls | grep -q "[0-9]\+\.${name}"; then
    echo "$name already running"
    return 0
  fi
  screen -dmS "$name" "$@"
  echo "started $name"
}

start vespera-mongo mongod --config "$ROOT/infra/mongo/mongod.conf"
start vespera-redis redis-server "$ROOT/infra/redis/redis.conf"

sleep 2
screen -ls | grep vespera || true
