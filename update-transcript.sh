#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
JAR_PATH="${SCRIPT_DIR}/target/obsi-cli.jar"
DEFAULT_LOG="/Users/rappel/.gemini/antigravity/brain/dc1e849d-2e5c-4d32-90e6-00c8d353b681/.system_generated/logs/transcript_full.jsonl"
TARGET_JSONL="${SCRIPT_DIR}/ai-transcript.jsonl"
TARGET_MD="${SCRIPT_DIR}/ai-transcript.md"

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

SOURCE_JSONL=""
if [[ $# -ge 1 && -n "${1}" ]]; then
  SOURCE_JSONL="$1"
elif [[ -f "${DEFAULT_LOG}" ]]; then
  SOURCE_JSONL="${DEFAULT_LOG}"
else
  LATEST_LOG=""
  if compgen -G "${HOME}/.gemini/antigravity/brain/*/.system_generated/logs/transcript_full.jsonl" >/dev/null; then
    LATEST_LOG="$(ls -t "${HOME}"/.gemini/antigravity/brain/*/.system_generated/logs/transcript_full.jsonl 2>/dev/null | head -n 1 || true)"
  fi
  if [[ -n "${LATEST_LOG}" && -f "${LATEST_LOG}" ]]; then
    SOURCE_JSONL="${LATEST_LOG}"
  else
    SOURCE_JSONL="${TARGET_JSONL}"
  fi
fi

if [[ ! -f "${SOURCE_JSONL}" ]]; then
  echo "Error: Source transcript not found: ${SOURCE_JSONL}" >&2
  exit 1
fi

if [[ ! -f "${JAR_PATH}" ]]; then
  echo "Error: ${JAR_PATH} not found. Run ./build.sh first." >&2
  exit 1
fi

if [[ ! "${SOURCE_JSONL}" -ef "${TARGET_JSONL}" ]]; then
  cp "${SOURCE_JSONL}" "${TARGET_JSONL}"
fi

JAVA_BIN="$(resolve_java_bin)"
cd "${SCRIPT_DIR}"
"${JAVA_BIN}" -cp target/obsi-cli.jar scripts/FormatTranscript.java ai-transcript.jsonl ai-transcript.md
echo "Updated ${TARGET_MD} from ${SOURCE_JSONL}"
