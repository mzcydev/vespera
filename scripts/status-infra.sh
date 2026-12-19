#!/usr/bin/env bash
# Check that Vespera's MongoDB and Redis are reachable.
set -uo pipefail

echo -n "MongoDB 127.0.0.1:27018: "
if mongosh --quiet --port 27018 --eval 'db.adminCommand({ping:1}).ok' 2>/dev/null | grep -q 1; then
  echo OK
else
  echo FAIL
fi

echo -n "Redis 127.0.0.1:6380: "
if [ "$(redis-cli -p 6380 PING 2>/dev/null)" = "PONG" ]; then
  echo OK
else
  echo FAIL
fi
