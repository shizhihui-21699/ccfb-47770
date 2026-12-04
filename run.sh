#!/usr/bin/env bash
# 便捷运行: ./run.sh [edition.json] [--json] [--out plan.json]
#          ./run.sh serve [port]
# 若尚未编译则先执行 build.sh(含自测)。
set -euo pipefail
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$ROOT"

if [ ! -d target/classes ]; then
  ./build.sh
fi

JAVA_BIN="${JAVA:-}"
if [ -z "$JAVA_BIN" ]; then
  for d in /opt/homebrew/opt/openjdk@17 /opt/homebrew/opt/openjdk@21 /opt/homebrew/opt/openjdk /usr/libexec/java_home; do
    if [ -x "$d/bin/java" ]; then JAVA_BIN="$d/bin/java"; break; fi
  done
fi
if [ -z "$JAVA_BIN" ]; then
  if command -v /usr/libexec/java_home >/dev/null 2>&1; then
    JAVA_BIN="$(/usr/libexec/java_home 2>/dev/null)/bin/java" || JAVA_BIN="java"
  else
    JAVA_BIN="java"
  fi
fi
exec "$JAVA_BIN" -Dfile.encoding=UTF-8 -cp target/classes com.ccfb.press.cli.Main "$@"
