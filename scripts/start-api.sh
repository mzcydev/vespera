#!/usr/bin/env bash
# Build and start the Vespera control server in a screen session.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
mkdir -p "$ROOT/infra/logs"

cd "$ROOT"

# Local server settings and secrets (GPU key, JWT secret). Not tracked by git.
if [ -f "$ROOT/infra/vespera.env" ]; then
  set -a
  # shellcheck disable=SC1091
  . "$ROOT/infra/vespera.env"
  set +a
fi

./gradlew bootJar --no-daemon -q

if screen -ls | grep -q "[0-9]\+\.vespera-api"; then
  screen -S vespera-api -X quit
  sleep 1
fi

JAR="$(ls "$ROOT"/build/libs/control-server-*.jar | grep -v plain | head -1)"
# Bind loopback only: nginx is the public entry point.
screen -dmS vespera-api bash -c "exec java -jar '$JAR' --server.address=127.0.0.1 >> '$ROOT/infra/logs/api.log' 2>&1"
echo "started vespera-api with $JAR"
