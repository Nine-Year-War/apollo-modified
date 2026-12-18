#!/usr/bin/env bash
# Launches Apollo, from either a packaged deployment (apollo.jar next to this
# script) or a source checkout after ./mvnw package (target/apollo.jar).
#
# The client protocol, game cache and ports are set in data/server.properties.
# Any of them can be overridden for one run with JAVA_OPTS, e.g.:
#
#   JAVA_OPTS="-Dapollo.http.port=8080 -Xmx1g" ./run.sh
set -euo pipefail

cd "$(dirname "$0")"

if [[ -f apollo.jar ]]; then
  JAR="apollo.jar"
elif [[ -f target/apollo.jar ]]; then
  JAR="target/apollo.jar"
else
  echo "error: apollo.jar not found - build it first with: ./mvnw package" >&2
  exit 1
fi

if [[ ! -f data/server.properties ]]; then
  echo "error: data/server.properties not found - run this from the server directory." >&2
  exit 1
fi

# The cache revision: a -Dapollo.cache override wins over the properties file.
CACHE="$(sed -n 's/^cache[[:space:]]*=[[:space:]]*\([0-9]*\).*/\1/p' data/server.properties)"
if [[ "${JAVA_OPTS:-}" =~ -Dapollo\.cache=([0-9]+) ]]; then
  CACHE="${BASH_REMATCH[1]}"
fi

CACHE_DIR="data/fs/$CACHE"
if [[ ! -f "$CACHE_DIR/main_file_cache.dat" || ! -f "$CACHE_DIR/main_file_cache.idx0" ]]; then
  echo "error: no game cache in $CACHE_DIR/" >&2
  echo "       copy the client's main_file_cache.dat and main_file_cache.idx0..idx4 there first." >&2
  exit 1
fi

exec java \
  --enable-native-access=ALL-UNNAMED \
  ${JAVA_OPTS:-} \
  -jar "$JAR"
