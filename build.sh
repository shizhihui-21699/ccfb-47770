#!/usr/bin/env bash
# 零依赖构建脚本:用本机 JDK 编译主代码与自测,运行全部自测,再跑当晚样例。
# 用法: ./build.sh
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$ROOT"

# 1) 找到一个可用的 JDK(javac/java)
JAVAC_BIN="${JAVAC:-}"
JAVA_BIN="${JAVA:-}"
if [ -z "$JAVAC_BIN" ] && [ -n "${JAVA_HOME:-}" ] && [ -x "$JAVA_HOME/bin/javac" ]; then
  JAVAC_BIN="$JAVA_HOME/bin/javac"; JAVA_BIN="$JAVA_HOME/bin/java"
fi
if [ -z "$JAVAC_BIN" ]; then
  for d in /opt/homebrew/opt/openjdk@17 /opt/homebrew/opt/openjdk@21 /opt/homebrew/opt/openjdk /usr/local/opt/openjdk@17; do
    if [ -x "$d/bin/javac" ]; then JAVAC_BIN="$d/bin/javac"; JAVA_BIN="$d/bin/java"; break; fi
  done
fi
if [ -z "$JAVAC_BIN" ]; then JAVAC_BIN="javac"; JAVA_BIN="java"; fi
echo "[build] 使用编译器: $("$JAVAC_BIN" -version 2>&1)"

rm -rf target/classes target/test-classes
mkdir -p target/classes target/test-classes

# 2) 编译主代码(Java 17 语法,不依赖任何第三方库)
find src/main/java -name '*.java' > target/main-sources.txt
"$JAVAC_BIN" --release 17 -encoding UTF-8 -Xlint:all -d target/classes @target/main-sources.txt

# 3) 编译自测
find src/test/java -name '*.java' > target/test-sources.txt
"$JAVAC_BIN" --release 17 -encoding UTF-8 -cp target/classes -d target/test-classes @target/test-sources.txt

CP="target/classes:target/test-classes"

# 4) 运行自测(自带断言框架,失败时退出码非 0)
echo
echo "==================== 运行自测 ===================="
"$JAVA_BIN" -Dfile.encoding=UTF-8 -cp "$CP" com.ccfb.press.SelfTest

# 5) 运行样例:文本版面报告
echo
echo "==================== 样例:当晚版面分配(文本) ===================="
"$JAVA_BIN" -Dfile.encoding=UTF-8 -cp target/classes com.ccfb.press.cli.Main samples/sample-edition.json

# 6) 输出 JSON 方案并落盘
echo
echo "==================== 样例:JSON 输出 ===================="
"$JAVA_BIN" -Dfile.encoding=UTF-8 -cp target/classes \
  com.ccfb.press.cli.Main samples/sample-edition.json --json --out target/sample-plan.json >/dev/null
echo "[build] JSON 方案已写入 target/sample-plan.json"
echo
echo "[build] 全部完成 ✓"
