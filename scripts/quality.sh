#!/bin/sh
# Filename: quality.sh
# Created on: December 3, 2026
# Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
#
# Code quality without the tests.
#   scripts/quality.sh          report: every check runs to the end and the issues are counted (make quality)
#   scripts/quality.sh --gate   fast and strict: stops the commit on the first kind of issue (pre-commit hook)

cd "$(dirname "$0")/.." || exit 1

# Every source set that compiles on the build machine, tests included.
COMPILE="
  :core:desktopTestClasses :core:compileAndroidHostTest
  :data:desktopTestClasses :data:compileAndroidHostTest :data:compileAndroidDeviceTest
  :ui:desktopTestClasses :ui:compileAndroidHostTest
  :desktopApp:testClasses
  :androidApp:compileDebugKotlin :androidApp:compileDebugAndroidTestKotlin
"

if [ "$1" = "--gate" ]; then
  # shellcheck disable=SC2086
  exec ./gradlew spotlessCheck detekt $COMPILE -Pmind.strict=true --console=plain -q
fi

logs=build/quality
mkdir -p "$logs"
failed=0

row() { # name, status, count
  printf '  %-28s %-6s %s\n' "$1" "$2" "$3"
}

run() { # log name, command...
  log="$logs/$1.log"
  shift
  "$@" > "$log" 2>&1
}

echo "Running the quality checks (about two minutes)..."
run headers scripts/check-headers.sh
headers=$?
run style scripts/check-ui-style.sh
style=$?
run format ./gradlew spotlessCheck --continue --console=plain
format=$?
run detekt ./gradlew detekt --continue --console=plain
detekt=$?
# Everything is compiled again, otherwise the warnings of up-to-date files would not be printed.
# shellcheck disable=SC2086
run compile ./gradlew $COMPILE --rerun-tasks --no-build-cache --continue --console=plain
compile=$?

format_files=$(grep -E '^ {6}[^ ].*\.kts?$' "$logs/format.log" | sort -u | wc -l)
detekt_issues=$(grep -cE '\.kts?:[0-9]+:[0-9]+.*\[[A-Za-z]+\]' "$logs/detekt.log")
# A file compiled for two targets repeats its warnings: each place counts once.
grep -E '^w: file:' "$logs/compile.log" | sort -u > "$logs/warnings.txt"
warnings=$(wc -l < "$logs/warnings.txt")

status() { if [ "$1" -eq 0 ]; then echo ok; else echo FAIL; fi; }

echo
row "Check" "State" "Issues"
row "File headers" "$(status $headers)" ""
row "Style guide (UI)" "$(status $style)" ""
row "Format and unused imports" "$(status $format)" "$format_files file(s)"
row "detekt" "$(status $detekt)" "$detekt_issues finding(s)"
if [ "$compile" -ne 0 ]; then
  row "Compiler" "FAIL" "the build did not finish"
elif [ "$warnings" -gt 0 ]; then
  row "Compiler" "FAIL" "$warnings warning(s)"
else
  row "Compiler" "ok" "0 warning(s)"
fi

if [ "$warnings" -gt 0 ]; then
  echo
  echo "Most frequent compiler warnings:"
  sed -E 's/^w: file:[^ ]+ //' "$logs/warnings.txt" | sed -E "s/'[^']*'/'…'/g" | cut -c1-110 |
    sort | uniq -c | sort -rn | head -10
fi

for code in $headers $style $format $detekt $compile; do
  [ "$code" -eq 0 ] || failed=1
done
[ "$warnings" -eq 0 ] || failed=1
echo
echo "Full output in $logs/"
exit $failed
