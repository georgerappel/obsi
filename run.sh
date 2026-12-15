#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
JAR_PATH="${SCRIPT_DIR}/target/obsi-cli.jar"

resolve_java_bin() {
  if [[ -n "${JAVA_HOME:-}" ]] && [[ -x "${JAVA_HOME}/bin/java" ]]; then
    if "${JAVA_HOME}/bin/java" -version 2>&1 | grep -qE '"25(\.|")'; then
      echo "${JAVA_HOME}/bin/java"
      return 0
    fi
  fi
  if command -v java >/dev/null 2>&1 && java -version 2>&1 | grep -qE '"25(\.|")'; then
    command -v java
    return 0
  fi
  for candidate in \
    "/opt/homebrew/opt/openjdk@25/libexec/openjdk.jdk/Contents/Home/bin/java" \
    "/usr/local/opt/openjdk@25/libexec/openjdk.jdk/Contents/Home/bin/java"; do
    if [[ -x "${candidate}" ]]; then
      echo "${candidate}"
      return 0
    fi
  done
  if [[ -x "/usr/libexec/java_home" ]]; then
    local mac_java
    mac_java="$(/usr/libexec/java_home -v 25 2>/dev/null || true)"
    if [[ -n "${mac_java}" ]] && [[ -x "${mac_java}/bin/java" ]]; then
      echo "${mac_java}/bin/java"
      return 0
    fi
  fi
  echo "Error: Java 25 runtime not found." >&2
  exit 1
}

if [[ ! -f "${JAR_PATH}" ]]; then
  echo "Error: ${JAR_PATH} not found. Run ./build.sh first." >&2
  exit 1
fi

JAVA_BIN="$(resolve_java_bin)"
exec "${JAVA_BIN}" -jar "${JAR_PATH}" "$@"
