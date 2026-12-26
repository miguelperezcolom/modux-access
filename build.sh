#!/bin/bash
set -euo pipefail
export MAVEN_ARGS="-Dmaven.repo.local=${MODUX_REPO:-$PWD/.local/maven} -Dmaven.repo.local.tail=$HOME/.m2/repository"
export MAVEN_OPTS="${MAVEN_OPTS:-} -XX:ActiveProcessorCount=3"
for part in api code file main parser tree util; do
  MAVEN_OPTS="$MAVEN_OPTS --add-exports=jdk.compiler/com.sun.tools.javac.$part=ALL-UNNAMED"
done
if [[ -n "${MODUX_SOURCE:-}" ]]; then
  [[ $(git -C "$MODUX_SOURCE" rev-parse --short=8 HEAD) == 3591e223 ]]
  mvn -B -f "$MODUX_SOURCE/model-driven-generator" install -DskipTests
  mvn -B -f "$MODUX_SOURCE/plugin" install -DskipTests
fi
snapshot() {
  find system/control/control-custom/src -type f | LC_ALL=C sort | while read -r path; do
    shasum -a 256 "$path"
  done
}
mkdir -p .local
snapshot >.local/before
mvn -B modux:validate
for pass in 1 2; do
  mvn -B modux:generate
  snapshot >.local/after
  diff -u .local/before .local/after
  echo "Pass $pass preserved every custom source"
done
mvn -B -f system/control test
mvn -B -f system/control package -DskipTests
mvn -B -f integrations package
