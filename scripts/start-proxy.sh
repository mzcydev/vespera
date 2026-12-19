#!/usr/bin/env bash
# Install the Vespera nginx site and reload nginx.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
SRC="$ROOT/infra/nginx/vespera.mzcy.dev.conf"
DST="/etc/nginx/sites-available/vespera.mzcy.dev.conf"

# Publish the landing page and the Android debug APK.
WEB_DST="/var/www/vespera"
mkdir -p "$WEB_DST"
chmod 755 /var/www /var/www/vespera
APK="$ROOT/android/app/build/outputs/apk/debug/app-debug.apk"
APK_VERSION="0"
if [ -f "$APK" ]; then
  cp "$APK" "$WEB_DST/vespera.apk"
  chmod 644 "$WEB_DST/vespera.apk"
  # Version in the link bypasses the Cloudflare cache after a rebuild.
  APK_VERSION="$(stat -c %Y "$APK")"
else
  echo "note: no debug APK at $APK; /vespera.apk will return 404"
fi
sed "s/__APK_VERSION__/$APK_VERSION/" "$ROOT/infra/web/index.html" > "$WEB_DST/landing.html"

# Version file the Android app reads to find updates.
GRADLE_FILE="$ROOT/android/app/build.gradle.kts"
APP_NAME="$(python3 - "$GRADLE_FILE" <<'PY'
import re, sys
s = open(sys.argv[1]).read()
m = re.search(r'val appVersionName[\s\S]*?\?: "([^"]+)"', s)
print(m.group(1) if m else '0.1.0')
PY
)"
APP_CODE="$(python3 - "$GRADLE_FILE" <<'PY'
import re, sys
s = open(sys.argv[1]).read()
m = re.search(r'val appVersionCode[\s\S]*?\?: ([0-9]+)', s)
print(m.group(1) if m else '1')
PY
)"
cat > "$WEB_DST/vespera-version.json" <<EOF
{"versionCode":${APP_CODE:-1},"versionName":"${APP_NAME:-0.1.0}","apkUrl":"https://vespera.mzcy.dev/vespera.apk?v=$APK_VERSION"}
EOF
chmod 644 "$WEB_DST/vespera-version.json"
cp "$WEB_DST/landing.html" "$WEB_DST/index.html"
chmod 644 "$WEB_DST/landing.html" "$WEB_DST/index.html"

# Web app static files: /var/www/vespera/app (served at / on the web hosts).
rm -rf "$WEB_DST/app"
cp -r "$ROOT/infra/web/app" "$WEB_DST/app"
# Put the current APK version into the in-app download link.
sed -i "s/__APK_VERSION__/$APK_VERSION/g" "$WEB_DST/app/app.js"
# Version label and git branch for the footer.
GIT_BRANCH_NAME="${GIT_BRANCH:-$(git -C "$ROOT" rev-parse --abbrev-ref HEAD 2>/dev/null || echo unknown)}"
RELEASE_CHANNEL="${RELEASE_CHANNEL:-development}"
case "$RELEASE_CHANNEL" in
  release) VERSION_LABEL="Release ${APP_NAME:-0.1.0}" ;;
  prerelease|pre-release|alpha) VERSION_LABEL="Alpha ${APP_NAME:-0.1.0}" ;;
  *) VERSION_LABEL="Development Edition" ;;
esac
sed -i -e "s|__VERSION_LABEL__|$VERSION_LABEL|g" -e "s|__GIT_BRANCH__|$GIT_BRANCH_NAME|g" "$WEB_DST/app/app.js"
chmod -R a+rX "$WEB_DST/app"

cp "$SRC" "$DST"
ln -sf "$DST" /etc/nginx/sites-enabled/vespera.mzcy.dev.conf
# Debian default site listens on port 80 for all addresses; disable it.
rm -f /etc/nginx/sites-enabled/default
nginx -t
if pgrep -x nginx >/dev/null; then
  nginx -s reload
  echo "nginx reloaded"
else
  nginx
  echo "nginx started"
fi
