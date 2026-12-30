#!/bin/sh
# Builds target/ChronusPortals.jar in Docker (Maven, JDK 8, Java 6 class files), with the tests.
#
# Needs a CraftBukkit 1.2.5 jar to compile against, in deps/craftbukkit.jar. If it is not
# there, it is taken from the legacy-core:craftbukkit-1.2.5 image (docker compose build legacy-hub).
# Nothing from it ends up in the jar. Its SHA-256 is checked before every build.
set -e
cd "$(dirname "$0")"

# CraftBukkit 1.2.5-R5.1 (build 2266), the jar the GitHub workflow uses.
CRAFTBUKKIT_SHA256=564ec7165be062a9df0120754aecf1bea2ead5eff99ec8fa249f3db22b0386ca
# Pinned as tag@digest, so a rebuild never changes the build tools.
MAVEN_IMAGE=maven:3.9.16-eclipse-temurin-8@sha256:0f402712b7a469189cfea5ec69cdcadcb32b22aaf1ea62777ab925c3d8470175

deps="$PWD/deps"
mkdir -p "$deps"
if [ ! -f "$deps/craftbukkit.jar" ]; then
    if ! docker image inspect legacy-core:craftbukkit-1.2.5 >/dev/null 2>&1; then
        echo "No CraftBukkit jar: put a CraftBukkit 1.2.5 jar in deps/craftbukkit.jar (it is not bundled)." >&2
        exit 1
    fi
    cid=$(docker create legacy-core:craftbukkit-1.2.5 true)
    trap 'docker rm "$cid" >/dev/null; rm -f "$deps/craftbukkit.jar.part"' EXIT
    # To a temporary name first: a failed copy never leaves a jar that looks complete.
    docker cp "$cid:/opt/core/server.jar" "$deps/craftbukkit.jar.part" >/dev/null
    mv "$deps/craftbukkit.jar.part" "$deps/craftbukkit.jar"
fi
if ! echo "$CRAFTBUKKIT_SHA256  $deps/craftbukkit.jar" | sha256sum -c --status; then
    echo "deps/craftbukkit.jar is not CraftBukkit 1.2.5-R5.1 (its SHA-256 does not match): remove it, or put that jar there." >&2
    exit 1
fi

# The source is mounted read-only and built in a copy inside the container; only target/ is
# writable. The named volume keeps Maven's downloads between builds.
mkdir -p target
docker run --rm \
    -v "$PWD/pom.xml":/src/pom.xml:ro -v "$PWD/src":/src/src:ro -v "$deps":/src/deps:ro \
    -v "$PWD/target":/out -v chronus-portals-m2:/root/.m2 \
    "$MAVEN_IMAGE" \
    sh -c "cp -r /src /build && cd /build && mvn -q -B package; status=\$?
           if [ \$status -eq 0 ]; then cp target/ChronusPortals.jar /out/; fi
           chown -R $(id -u):$(id -g) /out; exit \$status"

echo "Built target/ChronusPortals.jar"
