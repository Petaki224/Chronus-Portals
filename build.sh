#!/bin/sh
# Builds target/ChronusPortals.jar in Docker (Maven, JDK 8, Java 6 class files).
#
# Needs a CraftBukkit 1.2.5 jar to compile against, in deps/craftbukkit.jar. If it is not
# there, it is taken from the legacy-core:craftbukkit-1.2.5 image (docker compose build legacy-hub).
# Nothing from it ends up in the jar.
set -e
cd "$(dirname "$0")"

deps="$PWD/deps"
mkdir -p "$deps"
if [ ! -f "$deps/craftbukkit.jar" ]; then
    if ! docker image inspect legacy-core:craftbukkit-1.2.5 >/dev/null 2>&1; then
        echo "No CraftBukkit jar: put a CraftBukkit 1.2.5 jar in deps/craftbukkit.jar (it is not bundled)." >&2
        exit 1
    fi
    cid=$(docker create legacy-core:craftbukkit-1.2.5)
    docker cp "$cid:/opt/core/server.jar" "$deps/craftbukkit.jar" >/dev/null
    docker rm "$cid" >/dev/null
fi

# The named volume keeps Maven's downloads between builds.
docker run --rm \
    -v "$PWD":/src -v chronus-portals-m2:/root/.m2 -w /src \
    maven:3.9.16-eclipse-temurin-8 \
    sh -c "mvn -q -B clean package; status=\$?; chown -R $(id -u):$(id -g) target; exit \$status"

echo "Built target/ChronusPortals.jar"
