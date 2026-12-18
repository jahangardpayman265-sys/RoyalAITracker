#!/usr/bin/env sh
# Bootstrap Gradle 8.9 without requiring a separately committed wrapper JAR.
set -eu
APP_HOME=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
GRADLE_VERSION=8.9
if [ -n "${GRADLE_USER_HOME:-}" ]; then
  CACHE_BASE="$GRADLE_USER_HOME"
else
  CACHE_BASE="${HOME}/.gradle"
fi
DIST="$CACHE_BASE/royal-wrapper/gradle-$GRADLE_VERSION"
GRADLE="$DIST/bin/gradle"
if [ ! -x "$GRADLE" ]; then
  mkdir -p "$CACHE_BASE/royal-wrapper"
  ZIP="$CACHE_BASE/royal-wrapper/gradle-$GRADLE_VERSION-bin.zip"
  URL="https://services.gradle.org/distributions/gradle-$GRADLE_VERSION-bin.zip"
  if command -v curl >/dev/null 2>&1; then
    curl -fL "$URL" -o "$ZIP"
  elif command -v wget >/dev/null 2>&1; then
    wget -O "$ZIP" "$URL"
  else
    echo "Install curl or wget to download Gradle $GRADLE_VERSION." >&2
    exit 1
  fi
  if command -v unzip >/dev/null 2>&1; then
    unzip -q -o "$ZIP" -d "$CACHE_BASE/royal-wrapper"
  else
    echo "Install unzip to extract Gradle." >&2
    exit 1
  fi
fi
exec "$GRADLE" -p "$APP_HOME" "$@"
