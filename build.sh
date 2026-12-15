#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"

resolve_java_home() {
  if [[ -n "${JAVA_HOME:-}" ]] && [[ -x "${JAVA_HOME}/bin/java" ]]; then
    if "${JAVA_HOME}/bin/java" -version 2>&1 | grep -qE '"25(\.|")'; then
      return 0
    fi
  fi
  if command -v java >/dev/null 2>&1 && java -version 2>&1 | grep -qE '"25(\.|")'; then
    JAVA_HOME="$(dirname "$(dirname "$(command -v java)")")"
    export JAVA_HOME
    return 0
  fi
  for candidate in \
    "/opt/homebrew/opt/openjdk@25/libexec/openjdk.jdk/Contents/Home" \
    "/usr/local/opt/openjdk@25/libexec/openjdk.jdk/Contents/Home"; do
    if [[ -x "${candidate}/bin/java" ]]; then
      export JAVA_HOME="${candidate}"
      export PATH="${JAVA_HOME}/bin:${PATH}"
      return 0
    fi
  done
  if [[ -x "/usr/libexec/java_home" ]]; then
    local mac_java
    mac_java="$(/usr/libexec/java_home -v 25 2>/dev/null || true)"
    if [[ -n "${mac_java}" ]] && [[ -x "${mac_java}/bin/java" ]]; then
      export JAVA_HOME="${mac_java}"
      export PATH="${JAVA_HOME}/bin:${PATH}"
      return 0
    fi
  fi
  echo "Error: Java 25 runtime not found. Set JAVA_HOME to a JDK 25 installation." >&2
  exit 1
}

resolve_java_home
cd "${SCRIPT_DIR}"
if [[ -d "${HOME}/.m2/repository/com/fasterxml/jackson/core/jackson-databind" ]] \
   && [[ -d "${HOME}/.m2/repository/org/apache/maven/surefire/surefire-junit-platform" ]]; then
  ./mvnw -B -o package
else
  ./mvnw -B package
fi
