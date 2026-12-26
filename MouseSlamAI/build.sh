#!/usr/bin/env bash
# Requires JDK 25, curl and sha256sum; run from extracted project.
set -euo pipefail
cd "$(dirname "$0")"
mkdir -p build-deps
while IFS=$'\t' read -r name url hash; do
  [[ -n "$name" ]] || continue
  [[ -f "build-deps/$name" ]] || curl --fail --location --silent --show-error "$url" -o "build-deps/$name"
  printf '%s  %s\n' "$hash" "build-deps/$name" | sha256sum -c -
done < dependencies.tsv
rm -rf target/direct-classes target/direct-test-classes
mkdir -p target/direct-classes target/direct-test-classes
CP="$(cut -f1 dependencies.tsv | sed 's|^|build-deps/|' | paste -sd: -)"
SOURCES=(Diagnostics.java MouseSlamAI.java OpenAI.java Policy.java RateGate.java Store.java)
TESTS=(SmokeTest.java)
javac --release 25 -encoding UTF-8 -cp "$CP" -d target/direct-classes "${SOURCES[@]}"
javac --release 25 -encoding UTF-8 -cp "target/direct-classes:$CP" -d target/direct-test-classes "${TESTS[@]}"
java -cp "target/direct-classes:target/direct-test-classes:$CP" com.mouseslam.ai.SmokeTest
cp plugin.yml config.yml guide.txt target/direct-classes/
jar --create --file target/MouseSlamAI-1.0.jar -C target/direct-classes .
sha256sum target/MouseSlamAI-1.0.jar
